"""Measure Gemini with public, synthetic input. The key stays on this machine."""
import argparse
import json
import os
import statistics
import time
import urllib.request

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('fixture', help='UTF-8 file with synthetic or authorized source passages')
    parser.add_argument('--runs', type=int, choices=range(1, 11), default=1)
    args = parser.parse_args()
    key = os.environ.get('GEMINI_API_KEY')
    if not key:
        parser.error('GEMINI_API_KEY is missing')
    with open(args.fixture, encoding='utf-8') as file:
        prompt = 'Aşağıdaki kaynakları Türkçe, doğrulanabilir 3–5 cümlede özetle. Belirsizliği belirt.\n' + file.read()
    request = urllib.request.Request(
        'https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent',
        data=json.dumps({'contents': [{'parts': [{'text': prompt}]}]}).encode(),
        headers={'x-goog-api-key': key, 'Content-Type': 'application/json'},
    )
    results = []
    for _ in range(args.runs):
        start = time.monotonic()
        with urllib.request.urlopen(request, timeout=45) as response:
            payload = json.load(response)
        usage = payload.get('usageMetadata', {})
        if not payload.get('candidates') or 'promptTokenCount' not in usage:
            raise RuntimeError('Gemini did not return a measurable summary')
        tokens_in = usage['promptTokenCount']
        tokens_out = usage.get('candidatesTokenCount', 0) + usage.get('thoughtsTokenCount', 0)
        results.append({'total_ms': round((time.monotonic()-start)*1000), 'input_tokens': tokens_in,
                        'output_tokens_including_thinking': tokens_out,
                        'list_price_usd': (tokens_in*.30 + tokens_out*2.50)/1_000_000})
    print(json.dumps({'runs': results, 'median_ms': statistics.median(r['total_ms'] for r in results)}, indent=2))

if __name__ == '__main__':
    main()
