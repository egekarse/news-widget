#include "Onnx.h"
#include <onnxruntime/onnxruntime_c_api.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>

// GzModel is ONNX Runtime's session and GzValue its value; Swift never looks inside.
static const OrtApi *api;
static OrtEnv *env;
static pthread_once_t once = PTHREAD_ONCE_INIT;

static void start(void) {
    api = OrtGetApiBase()->GetApi(ORT_API_VERSION);
    if (!api) return;
    OrtStatus *s = api->CreateEnv(ORT_LOGGING_LEVEL_ERROR, "gozet", &env);
    if (s) { api->ReleaseStatus(s); env = NULL; return; }
    s = api->DisableTelemetryEvents(env);
    if (s) api->ReleaseStatus(s);
}

/// True when the call failed; its words go to `error`.
static _Bool failed(OrtStatus *s, char *error, size_t room) {
    if (!s) return 0;
    if (error && room) snprintf(error, room, "%s", api->GetErrorMessage(s));
    api->ReleaseStatus(s);
    return 1;
}

GzModel *gz_open(const char *path, int threads, char *error, size_t room) {
    pthread_once(&once, start);
    if (!env) { if (error && room) snprintf(error, room, "no environment"); return NULL; }
    OrtSessionOptions *options = NULL;
    OrtSession *session = NULL;
    if (failed(api->CreateSessionOptions(&options), error, room)) return NULL;
    if (failed(api->SetIntraOpNumThreads(options, threads), error, room) ||
        failed(api->SetSessionGraphOptimizationLevel(options, ORT_ENABLE_ALL), error, room) ||
        failed(api->CreateSession(env, path, options, &session), error, room)) session = NULL;
    api->ReleaseSessionOptions(options);
    return (GzModel *)session;
}

void gz_close(GzModel *model) { if (model) api->ReleaseSession((OrtSession *)model); }

_Bool gz_run(GzModel *model, const GzInput *inputs, size_t inputCount, const char *const *names, size_t count, GzValue **out, char *error, size_t room) {
    static const ONNXTensorElementDataType types[] = {ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT, ONNX_TENSOR_ELEMENT_DATA_TYPE_INT64, ONNX_TENSOR_ELEMENT_DATA_TYPE_BOOL};
    OrtMemoryInfo *memory = NULL;
    for (size_t i = 0; i < count; i++) out[i] = NULL;
    if (failed(api->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault, &memory), error, room)) return 0;
    OrtValue **values = calloc(inputCount + 1, sizeof *values);
    const char **keys = calloc(inputCount + 1, sizeof *keys);
    _Bool ok = values && keys;
    for (size_t i = 0; ok && i < inputCount; i++) {
        keys[i] = inputs[i].name;
        ok = !failed(api->CreateTensorWithDataAsOrtValue(memory, inputs[i].data, inputs[i].bytes, inputs[i].shape, inputs[i].rank, types[inputs[i].type], &values[i]), error, room);
    }
    if (ok) ok = !failed(api->Run((OrtSession *)model, NULL, keys, (const OrtValue *const *)values, inputCount, names, count, (OrtValue **)out), error, room);
    if (!ok) for (size_t i = 0; i < count; i++) { gz_free(out[i]); out[i] = NULL; }
    if (values) for (size_t i = 0; i < inputCount; i++) if (values[i]) api->ReleaseValue(values[i]);
    free(values);
    free(keys);
    api->ReleaseMemoryInfo(memory);
    return ok;
}

size_t gz_shape(GzValue *value, int64_t *shape, size_t room) {
    OrtTensorTypeAndShapeInfo *info = NULL;
    size_t rank = 0;
    if (failed(api->GetTensorTypeAndShape((OrtValue *)value, &info), NULL, 0)) return 0;
    if (failed(api->GetDimensionsCount(info, &rank), NULL, 0) || rank > room || failed(api->GetDimensions(info, shape, rank), NULL, 0)) rank = 0;
    api->ReleaseTensorTypeAndShapeInfo(info);
    return rank;
}

const void *gz_data(GzValue *value, size_t *elements) {
    OrtTensorTypeAndShapeInfo *info = NULL;
    void *data = NULL;
    *elements = 0;
    if (failed(api->GetTensorTypeAndShape((OrtValue *)value, &info), NULL, 0)) return NULL;
    if (!failed(api->GetTensorShapeElementCount(info, elements), NULL, 0) && failed(api->GetTensorMutableData((OrtValue *)value, &data), NULL, 0)) data = NULL;
    api->ReleaseTensorTypeAndShapeInfo(info);
    return data;
}

void gz_free(GzValue *value) { if (value) api->ReleaseValue((OrtValue *)value); }
