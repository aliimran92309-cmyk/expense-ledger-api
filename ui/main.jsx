import React, {useEffect, useState} from 'react'
import {createRoot} from 'react-dom/client'
import './style.css'

const defaults = {category:'', from:'', to:'', size:'5', page:0}
const money = value => value.replace(/\B(?=(\d{3})+\.)/g, ',')
const cents = value => BigInt(value.replace('.', ''))

function AddExpense({refresh}) {
  const [saving, setSaving] = useState(false)
  const [message, setMessage] = useState('')
  async function save(event) {
    event.preventDefault()
    const form = event.currentTarget
    const input = Object.fromEntries(new FormData(form))
    if (!input.category.trim() || !/[1-9]/.test(input.amount)) {
      setMessage('Enter a category and an amount above zero.')
      return
    }
    setSaving(true)
    setMessage('')
    try {
      const response = await fetch('/expenses', {
        method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(input)
      })
      if (!response.ok) throw Error()
      form.reset()
      setMessage('Saved. Current filters still apply.')
      refresh()
    } catch {
      setMessage('Could not confirm the save. Check the ledger before trying again.')
    } finally {
      setSaving(false)
    }
  }
  return <section>
    <h2>New expense</h2>
    <form onSubmit={save}>
      <fieldset disabled={saving}>
        <label>Category<input name="category" required pattern="[A-Za-z ]+" maxLength="40" placeholder="e.g. Transit" /></label>
        <label>Amount<input name="amount" required inputMode="decimal" pattern="[0-9]{1,10}([.][0-9]{1,2})?" placeholder="0.00" /></label>
        <label>Spent on<input name="spentOn" required type="date" /></label>
        <button>{saving ? 'Saving…' : 'Add expense'}</button>
      </fieldset>
      <small role="status">{message}</small>
    </form>
  </section>
}

function Results({data, query, change}) {
  const {groups, total, count, rows} = data
  const pages = Math.max(1, Math.ceil(count / query.size))
  return <>
    <div className="overview">
      <section className="total">
        <h2>Filtered spending</h2>
        <strong>{money(total)}</strong>
        <span>{count} {count === 1 ? 'expense' : 'expenses'} · All matching pages</span>
      </section>
      <section>
        <h2>By category</h2>
        {!count && <p>No spending in this selection.</p>}
        {groups.map(group => <div className="group" key={group.category}>
          <div>{group.category}<b>{money(group.total)}</b></div>
          <div className="track" aria-hidden="true">
            <div style={{width:Number(cents(group.total)*10000n/cents(total))/100+'%'}} />
          </div>
        </div>)}
      </section>
    </div>
    <section>
      <h2>Expenses</h2>
      {count ? <table aria-label="Matching expenses">
        <thead><tr><th>Date</th><th>Category</th><th>Amount</th></tr></thead>
        <tbody>{rows.map(row => <tr key={row.id}>
          <td>{row.spentOn}</td><td>{row.category}</td><td>{money(row.amount)}</td>
        </tr>)}</tbody>
      </table> : <p>No matches. Clear filters or add an expense.</p>}
      <nav aria-label="Pagination">
        <button disabled={!query.page} onClick={()=>change({page:query.page-1})}>Previous</button>
        <span>Page {query.page+1} of {pages}</span>
        <button disabled={query.page+1>=pages} onClick={()=>change({page:query.page+1})}>Next</button>
      </nav>
    </section>
  </>
}

function App() {
  const [query, setQuery] = useState(defaults)
  const [result, setResult] = useState({})
  const change = patch => setQuery(old => ({...old, page:0, ...patch}))
  useEffect(() => {
    const controller = new AbortController()
    const params = new URLSearchParams(Object.entries(query).filter(([,v])=>v!==''))
    async function load() {
      try {
        const response = await fetch('/expenses/dashboard?'+params, {signal:controller.signal})
        if (!response.ok) throw Error(response.status === 400 ? 'Check the category and date range.' : '')
        const data = await response.json()
        if (!controller.signal.aborted) setResult({query, data})
      } catch (error) {
        if (!controller.signal.aborted) setResult({query, error:error.message.startsWith('Check') ? error.message : 'Could not load expenses.'})
      }
    }
    load()
    return () => controller.abort()
  }, [query])
  const field = name => ({value:query[name], onChange:e=>change({[name]:e.target.value})})
  return <main>
    <header><div><small>LEDGER / LOCAL DEMO</small><h1>Spending overview</h1></div><span>Synthetic data only</span></header>
    <section className="filters" aria-label="Filters">
      <label>Filter category<input {...field('category')} placeholder="All categories" maxLength="40" /></label>
      <label>From<input type="date" {...field('from')} /></label>
      <label>Through<input type="date" {...field('to')} /></label>
      <label>Rows<select {...field('size')}>{[1,5,10,25].map(n=><option key={n}>{n}</option>)}</select></label>
      <button onClick={()=>setQuery({...defaults})}>Clear filters</button>
    </section>
    <div className="layout">
      <div aria-live="polite">
        {result.query !== query ? <section role="status">Loading expenses…</section> :
          result.error ? <section role="alert">{result.error} <button onClick={()=>change({page:query.page})}>Retry</button></section> :
          <Results data={result.data} query={query} change={change} />}
      </div>
      <AddExpense refresh={()=>change({})}/>
    </div>
  </main>
}

createRoot(document.getElementById('root')).render(<App/>)
