import { useEffect, useState } from "react";
import { api } from "./api";

const CLOUDS = ["azure"];
const HYPERVISORS = ["docker", "virtualbox"];

export default function DeployForm({ onCreated }) {
  const [form, setForm] = useState({
    repoUrl: "",
    branch: "",
    deployType: "private",
    cloud: "azure",
    compute: "ec2",
    hypervisor: "docker",
    hostPort: 9090,
    appPort: 8081,
  });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [branches, setBranches] = useState([]);

  // For GitHub URLs, load the branch list so the user can pick one
  useEffect(() => {
    const m = form.repoUrl
      .trim()
      .match(/^https:\/\/github\.com\/([^/]+)\/([^/]+?)(?:\.git)?\/?$/);
    if (!m) {
      setBranches([]);
      return;
    }
    const ctrl = new AbortController();
    const timer = setTimeout(() => {
      fetch(
        `https://api.github.com/repos/${m[1]}/${m[2]}/branches?per_page=100`,
        { signal: ctrl.signal },
      )
        .then((r) => (r.ok ? r.json() : Promise.reject()))
        .then((list) => setBranches(list.map((b) => b.name)))
        .catch(() => setBranches([]));
    }, 600);
    return () => {
      clearTimeout(timer);
      ctrl.abort();
    };
  }, [form.repoUrl]);

  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value });
  const isPublic = form.deployType === "public";

  async function submit(e) {
    e.preventDefault();
    setError("");
    setBusy(true);
    try {
      const created = await api("/deployments", {
        method: "POST",
        body: JSON.stringify({
          ...form,
          cloud: isPublic ? form.cloud : "none",
          hostPort: Number(form.hostPort),
          appPort: Number(form.appPort),
        }),
      });
      onCreated(created);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="card" onSubmit={submit}>
      <h2>New deployment</h2>

      <label>
        Git repository URL <small>(leave empty to deploy the sample app)</small>
        <input
          value={form.repoUrl}
          onChange={(e) =>
            setForm({ ...form, repoUrl: e.target.value, branch: "" })
          }
          placeholder="https://github.com/you/app.git"
        />
      </label>

      <label>
        Branch <small>(empty = the repository's default branch)</small>
        {branches.length > 0 ? (
          <select value={form.branch} onChange={set("branch")}>
            <option value="">(default branch)</option>
            {branches.map((b) => (
              <option key={b}>{b}</option>
            ))}
          </select>
        ) : (
          <input
            value={form.branch}
            onChange={set("branch")}
            placeholder="default branch"
          />
        )}
      </label>

      <div className="row">
        <label>
          Deployment type
          <select value={form.deployType} onChange={set("deployType")}>
            <option value="private">Private</option>
            <option value="public">Public</option>
          </select>
        </label>

        {isPublic ? (
          <>
            <label>
              Cloud
              <select value={form.cloud} onChange={set("cloud")}>
                {CLOUDS.map((c) => (
                  <option key={c}>{c}</option>
                ))}
              </select>
            </label>
            {form.cloud === "aws" && (
              <label>
                Compute
                <select value={form.compute} onChange={set("compute")}>
                  <option value="ec2">EC2</option>
                  <option value="lambda">Lambda</option>
                </select>
              </label>
            )}
          </>
        ) : (
          <label>
            Hypervisor
            <select value={form.hypervisor} onChange={set("hypervisor")}>
              {HYPERVISORS.map((h) => (
                <option key={h}>{h}</option>
              ))}
            </select>
          </label>
        )}

        <label>
          Host port
          <input
            type="number"
            min="1024"
            max="65535"
            value={form.hostPort}
            onChange={set("hostPort")}
          />
        </label>

        <label>
          App port <small>(inside the container)</small>
          <input
            type="number"
            min="1"
            max="65535"
            value={form.appPort}
            onChange={set("appPort")}
          />
        </label>
      </div>

      {error && <p className="error">{error}</p>}
      <button type="submit" disabled={busy}>
        {busy ? "Starting..." : "Deploy"}
      </button>
    </form>
  );
}
