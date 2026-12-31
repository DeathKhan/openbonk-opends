// Run with Playwright and a Chromium installation. No server or network required.
const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs');
const {chromium} = require('playwright');
const site = 'http://opends.test/index.html';
const docs = path.resolve(__dirname, '../../docs');
(async () => {
    const browser = await chromium.launch();
    try {
        for (const [width,height] of [[390,844],[1366,850],[320,650],[720,540],[844,390],[1024,768],[1920,1080]]) {
            const page = await browser.newPage({viewport:{width,height},reducedMotion:'reduce'});
            const errors = [];
            page.on('pageerror', error => errors.push(error.message));
            page.on('requestfailed', request => errors.push(request.url()));
            await page.route('**/*',route=>{
                const url=new URL(route.request().url());
                const file=path.resolve(docs,'.'+url.pathname);
                if (url.origin!=='http://opends.test' || !file.startsWith(docs+path.sep) || !fs.existsSync(file))
                    return route.abort();
                return route.fulfill({path:file});
            });
            await page.goto(site);
            await page.evaluate(() => document.fonts.ready);
            assert.ok(await page.evaluate(() => {
                const title = document.querySelector('h1');
                const family = getComputedStyle(title).fontFamily.split(',')[0].trim();
                return family === 'Alagard' && [...document.fonts].some(face =>
                    face.family === family && face.status === 'loaded') &&
                    title.clientHeight <= 2 * parseFloat(getComputedStyle(title).lineHeight) + 2;
            }));
            const layout = await page.evaluate(() => ({
                width:document.body.scrollWidth,
                bottom:Math.ceil(document.querySelector('.bottom').getBoundingClientRect().bottom),
                clipped:[...document.querySelectorAll('button,summary,h1,h2,.tour')]
                    .filter(x=>x.scrollWidth>x.clientWidth+2).map(x=>x.textContent)
            }));
            assert.ok(layout.width<=width);
            if(width===390 || width===1366) assert.ok(layout.bottom<=height);
            assert.deepEqual(layout.clipped,[]);
            const buttons=page.locator('.tour button');
            assert.ok(await buttons.count()>=5);
            for(let i=0;i<await buttons.count();i++){
                const button=buttons.nth(i), scene=await button.getAttribute('data-scene');
                await button.click();
                await page.waitForFunction(key=>['top','bottom'].every(side=>{
                    const image=document.querySelector('.'+side+' img');
                    return image.naturalWidth>0 && image.src.endsWith(key+'-'+side+'.png');
                }),scene,{timeout:4500});
                assert.equal(await button.getAttribute('aria-pressed'),'true');
            }
            await page.keyboard.press('ArrowRight');
            await page.waitForSelector('.tour button[data-scene=run][aria-pressed=true]');
            await page.locator('.enlarge').click();
            assert.equal(await page.locator('dialog').isVisible(),true);
            await page.keyboard.press('Escape');
            assert.equal(await page.locator('dialog').isVisible(),false);
            await page.locator('nav a[href="#run-setup"]').click();
            const pairs = page.locator('#run-setup .scene-pair');
            assert.equal(await pairs.count(), 3);
            for (const pair of await pairs.all()) {
                const screens = pair.locator('a');
                assert.equal(await screens.count(), 2);
                assert.match(await screens.first().getAttribute('href'), /-top\.png$/);
                assert.match(await screens.last().getAttribute('href'), /-bottom\.png$/);
            }
            const previews=page.locator('.guide .screen, .panel-shots a, .scene-pair .screen');
            assert.equal(await previews.count(),15);
            for(const link of await previews.all()) {
                await link.click();
                const shot=page.locator('dialog img');
                await shot.evaluate(img=>img.decode());
                assert.equal(await shot.getAttribute('src'),await link.evaluate(a=>a.href));
                assert.ok(await shot.getAttribute('alt'));
                await page.keyboard.press('Escape');
            }
            const setup=page.locator('#setup');
            assert.match(await setup.innerText(), /only copy of Megabonk is in DroidDeck or Steam/);
            assert.doesNotMatch(await setup.textContent(), /Find in DroidDeck|converter builds/i);
            await setup.getByRole('link',{name:'File requirements and troubleshooting'}).click();
            await page.waitForURL('**/install/opends.html');
            assert.ok(await page.getByRole('heading',{name:'Which file can I use?'}).isVisible());
            assert.match(await page.locator('#converter').innerText(), /public Alpha 12 download requires prepared Android game data/);
            assert.match(await page.locator('#converter').innerText(), /build the APK once on Linux/i);
            const build = page.getByRole('link',{name:'Build the personal installer on Linux'});
            assert.ok(await build.isVisible());
            const guide = new URL(await build.getAttribute('href'));
            assert.equal(guide.hostname, 'github.com');
            assert.match(guide.pathname, /^\/DeathKhan\/openbonk-opends\/blob\/.+\/opends\/release\/README\.md$/);
            assert.equal(guide.hash, '#build-and-verify-both-platforms');
            assert.doesNotMatch(await page.locator('article').textContent(), /Find in DroidDeck|converter builds/i);
            await page.locator('a[href="#droiddeck-saves"]').click();
            await page.waitForURL('**/install/opends.html#droiddeck-saves');
            await page.locator('#save-folder > summary').click();
            assert.ok(await page.locator('#save-folder code').isVisible());
            for(const id of ['folder','smaller-zip']) assert.equal(await page.locator('#'+id).count(),1);
            await page.waitForFunction(()=>[...document.images].every(i=>i.complete));
            assert.ok(await page.evaluate(()=>document.body.scrollWidth<=innerWidth &&
                [...document.images].every(i=>i.complete && i.naturalWidth>0)));
            assert.deepEqual(errors,[]);
            console.log('PASS',width,height,'bottom edge',layout.bottom);
            await page.close();
        }
    } finally { await browser.close(); }
})().catch(error=>{ console.error(error);process.exitCode=1; });
