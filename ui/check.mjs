import {chromium} from 'playwright'
import {spawn} from 'node:child_process'
import {once} from 'node:events'
import assert from 'node:assert/strict'

const app = spawn('java', ['-jar','target/expense-ledger-api-1.0.0.jar',
  '--server.port=0','--spring.datasource.url=jdbc:h2:mem:browser'])
app.stderr.pipe(process.stderr)
let browser
try {
  const port = await new Promise((resolve,reject) => {
    const timer = setTimeout(()=>reject(Error('Server startup timed out')),30000)
    app.once('exit',()=>{clearTimeout(timer); reject(Error('Server exited'))})
    app.stdout.on('data', chunk=>{
      const match = chunk.toString().match(/Tomcat started on port (\d+)/)
      if (match) { clearTimeout(timer); resolve(match[1]) }
    })
  })
  const url = 'http://127.0.0.1:'+port
  browser = await chromium.launch({executablePath:process.env.CHROMIUM})
  const page = await browser.newPage({timezoneId:'America/Los_Angeles', viewport:{width:1280,height:860}})
  page.setDefaultTimeout(6000)
  const errors = []
  page.on('pageerror',e=>errors.push(e.message))
  const label = name=>page.getByLabel(name,{exact:true})
  const click = name=>page.getByRole('button',{name,exact:true}).click()
  const total = value=>page.locator('strong').filter({hasText:value}).waitFor()
  await page.goto(url)
  await total('0.00')
  const day = '2026-01-02'
  for (const [category,amount,date] of [['food','10.10',day],['food','0.20',day],
    ['transit','2.00',day],['food','50.00','2026-01-01']]) {
    await label('Category').fill(category)
    await label('Amount').fill(amount)
    await label('Spent on').fill(date)
    const saved = page.waitForResponse(r=>r.request().method()==='POST')
    await click('Add expense')
    assert.equal((await saved).status(),201)
  }
  await total('62.30')
  assert.equal(await page.locator('tbody tr').count(),4)
  if (process.env.SCREENSHOT) await page.screenshot({path:process.env.SCREENSHOT,fullPage:true})
  console.log('PASS empty state, form POSTs and four-row ledger')
  await label('From').fill(day)
  await label('Through').fill(day)
  await page.getByRole('combobox').selectOption('1')
  const category = label('Filter category')
  await category.fill('food')
  await total('10.30')
  await page.getByText('2 expenses · All matching pages').waitFor()
  assert.equal(await page.locator('tbody tr').count(),1)
  assert.deepEqual(await page.locator('td').allTextContents(),[day,'food','0.20'])
  await click('Next')
  await page.getByText('Page 2 of 2').waitFor()
  await total('10.30')
  assert.equal(await page.locator('td').last().innerText(),'10.10')
  console.log('PASS inclusive date, exact total, page boundaries and date-only display')
  await category.fill('123')
  await page.getByRole('alert').waitFor()
  const pattern = '**/expenses/dashboard?*'
  const held = Promise.withResolvers()
  const release = Promise.withResolvers()
  const done = Promise.withResolvers()
  await page.route(pattern,async route=>{
    const result = await route.fetch()
    held.resolve()
    await release.promise
    await route.fulfill({response:result}).catch(()=>{})
    done.resolve()
  },{times:1})
  await category.fill('food')
  await held.promise
  await page.getByText('Loading expenses…').waitFor()
  await category.fill('transit')
  await total('2.00')
  release.resolve()
  await done.promise
  await page.evaluate(()=>new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve))))
  assert.equal(await page.locator('strong').innerText(),'2.00')
  assert.equal(await page.locator('td').nth(1).textContent(),'transit')
  console.log('PASS invalid filter and delayed food response after transit')
  await page.route(pattern,r=>r.fulfill({status:503}),{times:1})
  await click('Clear filters')
  await page.getByRole('alert').waitFor()
  await click('Retry')
  await total('62.30')
  await page.setViewportSize({width:375,height:812})
  assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
  assert.deepEqual(errors,[])
  console.log('PASS retry, clear filters and 375px overflow check')
} finally {
  if (browser) await browser.close()
  if (app.exitCode===null) { app.kill(); await once(app,'exit') }
}
