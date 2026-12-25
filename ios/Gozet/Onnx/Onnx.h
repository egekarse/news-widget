#ifndef GOZET_ONNX_H
#define GOZET_ONNX_H
#include <stddef.h>
#include <stdint.h>

// The few calls the voices need from ONNX Runtime's C interface. Microsoft no longer offers its Swift package.

typedef struct GzModel GzModel;
typedef struct GzValue GzValue;
typedef enum { GZ_FLOAT, GZ_INT64, GZ_BOOL } GzType;

/// The memory stays the caller's and must live until the run ends.
typedef struct {
    const char *name;
    GzType type;
    void *data;
    size_t bytes;
    const int64_t *shape;
    size_t rank;
} GzInput;

/// NULL when the file can't be used; `error` then says why.
GzModel *gz_open(const char *path, int threads, char *error, size_t room);
void gz_close(GzModel *model);
/// Fills `out` with one value for each name. False on a fault, and then nothing is left in `out`.
_Bool gz_run(GzModel *model, const GzInput *inputs, size_t inputCount, const char *const *names, size_t count, GzValue **out, char *error, size_t room);

/// What a run gave; NULL when it can't be read.
const void *gz_data(GzValue *value, size_t *elements);
size_t gz_shape(GzValue *value, int64_t *shape, size_t room);
void gz_free(GzValue *value);
#endif
