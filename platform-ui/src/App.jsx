import { useCallback, useEffect, useState } from 'react'
import { api } from './api'
import DeployForm from './DeployForm'
import DeploymentTable from './DeploymentTable'
import FirewallEditor from './FirewallEditor'

export default function App() {
  const [items, setItems] = useState([])
  const [selectedId, setSelectedId] = useState(null)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    try {
      setItems(await api('/deployments'))
      setError('')
    } catch (e) {
      setError(e.message)
    }
  }, [])

  useEffect(() => {
    load()
    const timer = setInterval(load, 4000)   // poll so the status updates by itself
    return () => clearInterval(timer)
  }, [load])

  async function redeploy(id) {
    try {
      await api(`/deployments/${id}/redeploy`, { method: 'POST' })
      load()
    } catch (e) {
      setError(e.message)
    }
  }

  const selected = items.find((d) => d.id === selectedId)

  return (
    <main>
      <h1>Hybrid Cloud Deployment Platform</h1>
      {error && <p className="error">{error}</p>}
      <DeployForm onCreated={(d) => { setSelectedId(d.id); load() }} />
      <DeploymentTable items={items} selectedId={selectedId} onSelect={setSelectedId} onRedeploy={redeploy} />
      {selected && <FirewallEditor key={selected.id} deployment={selected} onRedeploy={redeploy} />}
    </main>
  )
}
