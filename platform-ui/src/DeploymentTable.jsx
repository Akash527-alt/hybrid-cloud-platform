export default function DeploymentTable({
  items,
  selectedId,
  onSelect,
  onRedeploy,
}) {
  const getPrivateHost = (hypervisor) =>
    hypervisor === "virtualbox" ? "192.168.56.10" : "localhost";

  return (
    <div className="card">
      <h2>Deployments</h2>
      {items.length === 0 ? (
        <p className="muted">No deployments yet. Create one above.</p>
      ) : (
        <div className="scroll">
          <table>
            <thead>
              <tr>
                <th>#</th>
                <th>Type</th>
                <th>Target</th>
                <th>Port</th>
                <th>Status</th>
                <th>Build</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              {items.map((d) => (
                <tr
                  key={d.id}
                  className={d.id === selectedId ? "selected" : ""}
                >
                  <td>{d.id}</td>
                  <td>{d.deployType}</td>
                  <td>
                    {d.deployType === "private"
                      ? d.hypervisor
                      : d.cloud + (d.cloud === "aws" ? ` / ${d.compute}` : "")}
                  </td>
                  <td>{d.hostPort}</td>
                  <td>
                    <span className={`badge ${d.status}`}>{d.status}</span>
                  </td>
                  <td>{d.jenkinsBuild ? `#${d.jenkinsBuild}` : "-"}</td>
                  <td className="actions">
                    <button
                      className="secondary"
                      onClick={() => onSelect(d.id)}
                    >
                      Firewall
                    </button>
                    <button
                      className="secondary"
                      onClick={() => onRedeploy(d.id)}
                    >
                      Redeploy
                    </button>
                    {d.deployType === "private" && d.status === "SUCCESS" && (
                      <a
                        href={`http://${getPrivateHost(d.hypervisor)}:${d.hostPort}`}
                        target="_blank"
                        rel="noreferrer"
                      >
                        Open
                      </a>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
