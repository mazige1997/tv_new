/**
 * CSS 重复选择器校验(设计文档 §6.3, 对应需求 AC-1)
 * 统计 app.css 中每个选择器的定义次数,超过阈值报错。
 * 用法: node scripts/check-css.js  (npm run check:css)
 * 阈值: 同一选择器定义 >3 次失败(允许同 selector 的小量媒体/form 变体,阈值留 3)。
 */
const fs = require('fs');
const path = require('path');

const file = path.join(__dirname, '..', 'frontend', 'src', 'styles', 'app.css');
const css = fs.readFileSync(file, 'utf-8');
const lines = css.split('\n');

// 提取顶层选择器(行尾 { 的行),统计每个选择器的出现次数
const counts = new Map();
let inBlock = 0;
lines.forEach((line, i) => {
  for (const ch of line) {
    if (ch === '{') inBlock++;
    if (ch === '}') inBlock--;
  }
  if (inBlock !== 0) return; // 只统计顶层选择器
  // 逗号共享组(.a,.b { ... })是合法的单次定义,不计入重复;只统计独立定义。
  const m = line.match(/^([.#][^,{}]+?)\s*\{/) || line.match(/^([a-z][a-z0-9-]*)\s*\{/i);
  if (!m) return;
  const sel = m[1].trim();
  counts.set(sel, (counts.get(sel) || 0) + 1);
});

const THRESHOLD = 3;
const offenders = [...counts.entries()]
  .filter(([, n]) => n > THRESHOLD)
  .sort((a, b) => b[1] - a[1]);

if (offenders.length > 0) {
  console.error('CSS 校验失败:以下选择器定义次数超过阈值 ' + THRESHOLD + ':');
  offenders.forEach(([sel, n]) => console.error(`  ${n}x  ${sel}`));
  console.error('请在单一位置定义(用 CSS 变量区分差异),不要追加覆盖。见 docs/设计文档.md §1。');
  process.exit(1);
}
console.log(`CSS 校验通过: ${counts.size} 个选择器,无重复 >${THRESHOLD}`);
