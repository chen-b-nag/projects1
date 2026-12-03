// 并发抢购测试：node scripts/rush-test.mjs <url> [skuId] [total] [concurrency]
// 每个请求使用唯一 clientToken，统计 201/409/其他状态码。

const [, , url, skuIdArg = '9001', totalArg = '300', concurrencyArg = '100'] = process.argv;

if (!url) {
  console.error('usage: node scripts/rush-test.mjs <url> [skuId] [total] [concurrency]');
  process.exit(1);
}

const skuId = Number(skuIdArg);
const total = Number(totalArg);
const concurrency = Number(concurrencyArg);
const tokenPrefix = `rush-${Date.now()}-`;

const stats = { created: 0, conflict: 0, other: 0, errors: 0 };
const otherCodes = new Map();
let next = 0;

const startedAt = performance.now();

async function worker() {
  while (true) {
    const index = next++;
    if (index >= total) {
      return;
    }
    const payload = JSON.stringify({
      userId: 1,
      clientToken: `${tokenPrefix}${index}`,
      items: [{ skuId, quantity: 1 }],
      receiverName: 'Rush Test',
      receiverPhone: '13800000000',
      receiverAddress: 'Shanghai Pudong',
      remark: 'rush test',
    });

    try {
      const response = await fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: payload,
      });
      await response.arrayBuffer();
      if (response.status === 201) {
        stats.created++;
      } else if (response.status === 409) {
        stats.conflict++;
      } else {
        stats.other++;
        otherCodes.set(response.status, (otherCodes.get(response.status) ?? 0) + 1);
      }
    } catch {
      stats.errors++;
    }
  }
}

await Promise.all(Array.from({ length: Math.min(concurrency, total) }, worker));

console.log(JSON.stringify({
  total,
  concurrency,
  elapsedMs: Math.round(performance.now() - startedAt),
  tokenPrefix,
  ...stats,
  otherCodes: Object.fromEntries(otherCodes),
}, null, 2));
