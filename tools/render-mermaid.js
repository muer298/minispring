// 本地 Mermaid 渲染器：将 docs/*.mmd 输出为同名 .svg
// 用法：node tools/render-mermaid.js [pattern]   pattern 默认 "docs/*.mmd"
const fs = require('fs');
const path = require('path');
const { globSync } = require('fs');
const mermaid = require('mermaid');

async function renderAll(pattern) {
    mermaid.initialize({ startOnLoad: false, theme: 'default' });
    const files = globSync(pattern);
    for (const file of files) {
        const src = fs.readFileSync(file, 'utf8');
        // 给每个图生成独立 id，避免渲染器复用出错
        const id = path.basename(file, '.mmd').replace(/[^a-zA-Z0-9]/g, '_') + '_' + Date.now();
        try {
            const { svg } = await mermaid.render(id, src);
            const out = path.join(path.dirname(file), path.basename(file, '.mmd') + '.svg');
            fs.writeFileSync(out, svg, 'utf8');
            console.log(`[OK] ${path.basename(file)} -> ${path.basename(out)}  (${Buffer.byteLength(svg)} bytes)`);
        } catch (e) {
            console.error(`[FAIL] ${path.basename(file)}: ${e.message}`);
        }
    }
}

const pattern = process.argv[2] || 'docs/*.mmd';
renderAll(pattern).then(() => process.exit(0));
