import React, { useEffect, useState } from 'react';
import { api } from '../api/client.js';

export default function Queues({ projectId }) {
  const [queues, setQueues] = useState([]);
  const [stats, setStats] = useState({});
  const [form, setForm] = useState({ name: '', priority: 5, concurrencyLimit: 5 });
  const [showForm, setShowForm] = useState(false);

  function load() {
    if (!projectId) return;
    api.listQueues(projectId).then(async (qs) => {
      setQueues(qs);
      const entries = await Promise.all(qs.map(async (q) => [q.id, await api.queueStats(projectId, q.id)]));
      setStats(Object.fromEntries(entries));
    });
  }

  useEffect(load, [projectId]);

  async function createQueue(e) {
    e.preventDefault();
    await api.createQueue(projectId, {
      name: form.name,
      priority: Number(form.priority),
      concurrencyLimit: Number(form.concurrencyLimit),
    });
    setForm({ name: '', priority: 5, concurrencyLimit: 5 });
    setShowForm(false);
    load();
  }

  async function toggle(q) {
    if (q.status === 'ACTIVE') await api.pauseQueue(projectId, q.id);
    else await api.resumeQueue(projectId, q.id);
    load();
  }

  if (!projectId) return <p className="text-slate-500 text-sm">Select a project from the Dashboard first.</p>;

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-semibold text-slate-900">Queues</h1>
        <button onClick={() => setShowForm(!showForm)} className="bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg px-3 py-1.5 text-sm transition-colors">
          {showForm ? 'Cancel' : '+ New Queue'}
        </button>
      </div>

      {showForm && (
        <form onSubmit={createQueue} className="card mb-6 grid grid-cols-4 gap-3 items-end">
          <label className="text-xs text-slate-500 col-span-2">
            Name
            <input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })}
                   className="input w-full mt-1" />
          </label>
          <label className="text-xs text-slate-500">
            Priority (1=highest)
            <input type="number" min="1" max="10" value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value })}
                   className="input w-full mt-1" />
          </label>
          <label className="text-xs text-slate-500">
            Concurrency limit
            <input type="number" min="1" value={form.concurrencyLimit} onChange={(e) => setForm({ ...form, concurrencyLimit: e.target.value })}
                   className="input w-full mt-1" />
          </label>
          <button className="bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg px-3 py-2 text-sm col-span-4 transition-colors">Create Queue</button>
        </form>
      )}

      <div className="card p-0 overflow-hidden">
        <table className="w-full text-sm">
          <thead className="bg-slate-50 text-slate-500 text-xs uppercase border-b border-slate-200">
            <tr>
              <th className="text-left px-4 py-3">Name</th>
              <th className="text-left px-4 py-3">Status</th>
              <th className="text-left px-4 py-3">Priority</th>
              <th className="text-left px-4 py-3">Concurrency</th>
              <th className="text-left px-4 py-3">Queued</th>
              <th className="text-left px-4 py-3">Running</th>
              <th className="text-left px-4 py-3">Completed</th>
              <th className="text-left px-4 py-3">Failed</th>
              <th className="text-left px-4 py-3">DLQ</th>
              <th className="text-left px-4 py-3"></th>
            </tr>
          </thead>
          <tbody>
            {queues.map((q) => {
              const s = stats[q.id];
              return (
                <tr key={q.id} className="border-t border-slate-100 hover:bg-slate-50/60">
                  <td className="px-4 py-3 font-medium text-slate-900">{q.name}</td>
                  <td className="px-4 py-3">
                    <span className={`badge ${q.status === 'ACTIVE' ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-100 text-slate-500'}`}>
                      {q.status}
                    </span>
                  </td>
                  <td className="px-4 py-3 text-slate-700">{q.priority}</td>
                  <td className="px-4 py-3 text-slate-700">{q.concurrencyLimit}</td>
                  <td className="px-4 py-3 text-slate-700">{s?.queued ?? '–'}</td>
                  <td className="px-4 py-3 text-slate-700">{s?.running ?? '–'}</td>
                  <td className="px-4 py-3 text-emerald-600">{s?.completed ?? '–'}</td>
                  <td className="px-4 py-3 text-orange-600">{s?.failed ?? '–'}</td>
                  <td className="px-4 py-3 text-red-600">{s?.deadLettered ?? '–'}</td>
                  <td className="px-4 py-3">
                    <button onClick={() => toggle(q)} className="text-xs text-indigo-600 hover:text-indigo-800 font-medium">
                      {q.status === 'ACTIVE' ? 'Pause' : 'Resume'}
                    </button>
                  </td>
                </tr>
              );
            })}
            {queues.length === 0 && (
              <tr><td colSpan={10} className="px-4 py-8 text-center text-slate-500">No queues yet.</td></tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
