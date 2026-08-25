import React, { useEffect, useState } from 'react';
import { api } from '../api/client.js';

export default function Workers({ projectId }) {
  const [workers, setWorkers] = useState([]);

  function load() {
    if (!projectId) return;
    api.listWorkers(projectId).then(setWorkers).catch(() => {});
  }

  useEffect(() => {
    load();
    const interval = setInterval(load, 5000);
    return () => clearInterval(interval);
  }, [projectId]);

  if (!projectId) return <p className="text-slate-500 text-sm">Select a project from the Dashboard first.</p>;

  return (
    <div>
      <h1 className="text-2xl font-semibold mb-6 text-slate-900">Workers</h1>
      <p className="text-sm text-slate-500 mb-4">
        Includes the platform's embedded worker plus any remote workers that registered via <code className="bg-slate-100 px-1 py-0.5 rounded">POST /api/workers/register</code>.
      </p>
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {workers.map((w) => (
          <div key={w.id} className="card">
            <div className="flex justify-between items-start mb-2">
              <div className="font-medium text-slate-900">{w.workerKey}</div>
              <span className={`badge ${
                w.status === 'ONLINE' ? 'bg-emerald-100 text-emerald-700'
                : w.status === 'DRAINING' ? 'bg-amber-100 text-amber-700'
                : 'bg-slate-100 text-slate-500'
              }`}>{w.status}</span>
            </div>
            <p className="text-xs text-slate-500 mb-3">{w.hostname || 'unknown host'}</p>
            <div className="flex justify-between text-sm">
              <span className="text-slate-500">Load</span>
              <span className="text-slate-700">{w.currentLoad} / {w.concurrency}</span>
            </div>
            <div className="w-full bg-slate-100 rounded-full h-1.5 mt-1">
              <div className="bg-indigo-600 h-1.5 rounded-full" style={{ width: `${Math.min(100, (w.currentLoad / Math.max(1, w.concurrency)) * 100)}%` }} />
            </div>
            <p className="text-xs text-slate-500 mt-3">
              Last seen: {w.lastSeenAt ? new Date(w.lastSeenAt).toLocaleTimeString() : '–'}
            </p>
          </div>
        ))}
        {workers.length === 0 && <p className="text-slate-500 text-sm">No workers registered yet.</p>}
      </div>
    </div>
  );
}
