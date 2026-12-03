// 简单压测脚本：node scripts/loadtest.mjs <url> [total] [concurrency] [warmup]
// 依赖 Node 18+ 自带的 fetch，无需安装任何依赖。

const [, , url, totalArg = '3000', concurrencyArg = '50', warmupArg = '500'] = process.argv;

if (!url) {
  console.error('usage: node scripts/loadtest.mjs <url> [total] [concurrency] [warmup]');
  process.exit(1);
}

const total = Number(totalArg);
const concurrency = Number(concurrencyArg);
const warmup = Number(warmupArg);

async function run(count, conc) {
  const latencies = new Array(count);
  let next = 0;
  let errors = 0;
  const startedAt = performance.now();

  async function worker() {
    while (true) {
      const index = next++;
      if (index >= count) {
        return;
      }
      const begin = performance.now();
      try {
        const response = await fetch(url);
        await response.arrayBuffer();
        if (!response.ok) {
          errors++;
        }
      } catch {
        errors++;
      }
      latencies[index] = performance.now() - begin;
    }
  }

  await Promise.all(Array.from({ length: Math.min(conc, count) }, worker));

  const elapsedMs = performance.now() - startedAt;
  latencies.sort((a, b) => a - b);
  const percentile = (p) => latencies[Math.min(latencies.length - 1, Math.floor(latencies.length * p))];
  const sum = latencies.reduce((a, b) => a + b, 0);

  return {
    requests: count,
    concurrency: conc,
    elapsedMs: Math.round(elapsedMs),
    rps: Math.round((count / elapsedMs) * 1000),
    avgMs: Number((sum / count).toFixed(2)),
    p50Ms: Number(percentile(0.5).toFixed(2)),
    p95Ms: Number(percentile(0.95).toFixed(2)),
    p99Ms: Number(percentile(0.99).toFixed(2)),
    errors,
  };
}

if (warmup > 0) {
  const warmResult = await run(warmup, Math.min(concurrency, warmup));
  console.log(`warmup: ${JSON.stringify(warmResult)}`);
}

const result = await run(total, concurrency);
console.log(`result: ${JSON.stringify(result)}`);
