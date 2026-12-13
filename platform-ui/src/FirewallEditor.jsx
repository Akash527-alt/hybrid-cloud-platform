import { useCallback, useEffect, useState } from 'react'
import { api } from './api'

function RuleRow({ rule, onSave, onDelete }) {
  const [draft, setDraft] = useState(rule)
  const changed = JSON.stringify(draft) !== JSON.stringify(rule)
  const set = (key) => (e) => setDraft({ ...draft, [key]: e.target.value })

  return (
    <tr>
      <td>
        <select value={draft.protocol} onChange={set('protocol')}>
          <option>tcp</option><option>udp</option>
        </select>
      </td>
      <td><input type="number" value={draft.port} onChange={set('port')} /></td>
      <td><input value={draft.sourceCidr} onChange={set('sourceCidr')} /></td>
      <td><input value={draft.description || ''} onChange={set('description')} /></td>
      <td className="actions">
        <button disabled={!changed} onClick={() => onSave(draft)}>Save</button>
        <button className="danger" onClick={() => onDelete(rule.id)}>Delete</button>
      </td>
    </tr>
  )
}

export default function FirewallEditor({ deployment, onRedeploy }) {
  const [rules, setRules] = useState([])
  const [error, setError] = useState('')
  const [newRule, setNewRule] = useState({ protocol: 'tcp', port: 8081, sourceCidr: '0.0.0.0/0', description: '' })

  const load = useCallback(async () => {
    try {
      setRules(await api(`/deployments/${deployment.id}/firewall`))
    } catch (e) {
      setError(e.message)
    }
  }, [deployment.id])

  useEffect(() => { load() }, [load])

  async function run(action) {
    setError('')
    try {
      await action()
      await load()
    } catch (e) {
      setError(e.message)
    }
  }

  const save = (r) => run(() => api(`/firewall/${r.id}`, {
    method: 'PUT',
    body: JSON.stringify({ ...r, port: Number(r.port) }),
  }))
  const remove = (id) => run(() => api(`/firewall/${id}`, { method: 'DELETE' }))
  const add = (e) => {
    e.preventDefault()
    run(() => api(`/deployments/${deployment.id}/firewall`, {
      method: 'POST',
      body: JSON.stringify({ ...newRule, port: Number(newRule.port) }),
    }))
  }

  return (
    <div className="card">
      <h2>Firewall rules for deployment #{deployment.id}</h2>
      <p className="muted">
        Only the listed traffic is allowed; everything else is dropped. Saving changes the stored rules.
        Click <b>Apply (redeploy)</b> to push them to the server through the pipeline.
      </p>
      {error && <p className="error">{error}</p>}

      <table>
        <thead>
          <tr><th>Protocol</th><th>Port</th><th>Allowed source</th><th>Description</th><th></th></tr>
        </thead>
        <tbody>
          {rules.map((r) => <RuleRow key={r.id + JSON.stringify(r)} rule={r} onSave={save} onDelete={remove} />)}
          <tr className="new">
            <td>
              <select value={newRule.protocol} onChange={(e) => setNewRule({ ...newRule, protocol: e.target.value })}>
                <option>tcp</option><option>udp</option>
              </select>
            </td>
            <td><input type="number" value={newRule.port} onChange={(e) => setNewRule({ ...newRule, port: e.target.value })} /></td>
            <td><input value={newRule.sourceCidr} onChange={(e) => setNewRule({ ...newRule, sourceCidr: e.target.value })} /></td>
            <td><input value={newRule.description} onChange={(e) => setNewRule({ ...newRule, description: e.target.value })} placeholder="optional" /></td>
            <td className="actions"><button onClick={add}>Add rule</button></td>
          </tr>
        </tbody>
      </table>

      <button onClick={() => onRedeploy(deployment.id)}>Apply (redeploy)</button>
    </div>
  )
}
