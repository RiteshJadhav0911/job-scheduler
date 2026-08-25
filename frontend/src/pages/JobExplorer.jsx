import React, { useEffect, useState } from 'react';
import { api } from '../api/client.js';
import JobStatusBadge from '../components/JobStatusBadge.jsx';

const STATUSES = ['', 'QUEUED', 'SCHEDULED', 'CLAIMED', 'RUNNING', 'COMPLETED', 'FAILED', 'DEAD_LETTERED', 'CANCELLED'];

export default function JobExplorer({ projectId }) {
  const [queues, setQueues] = useState([]);
  const [queueId, setQueueId] = useState('');
  const [status, setStatus] = useState('');
  const [jobsPage, setJobsPage] = useState({ content: [], totalPages: 0 });
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState(null);
  const [showCreate, setShowCreate] = useState(false);
  const [form, setForm] = useState({ handler: 'noop', jobType: 'IMMEDIATE', payload: '{}', maxAttempts: 3, delayMs: '', runAt: '', cronExpression: '' });

  useEffect(() => {
    if (!projectId) return;
    api.listQueues(projectId).then((qs) => {
      setQueues(qs);
      if (qs.length > 0 && !queueId) setQueueId(String(qs[0].id));
    });
  }, [projectId]);

  function load() {
    if (!queueId) return;
    api.listJobs(queueId, status || undefined, page).then(setJobsPage);
  }

  useEffect(load, [queueId, status, page]);

  async function createJob(e) {
    e.preventDefault();
    await api.createJob({
      queueId: Number(queueId),
      jobType: form.jobType,
      handler: form.handler,
      payload: form.payload,
      maxAttempts: Number(form.maxAttempts),
      delayMs: form.jobType === 'DELAYED' && form.delayMs ? Number(form.delayMs) : undefined,
      runAt: form.jobType === 'SCHEDULED' && form.runAt ? new Date(form.runAt).toISOString() : undefined,
      cronExpression: form.jobType === 'RECURRING' ? form.cronExpression : undefined,
    });
    setShowCreate(false);
    setPage(0);
    load();
  }

  if (!projectId) return <p className="text-slate-500 text-sm">Select a project from the Dashboard first.</p>;

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-semibold text-slate-900">Job Explorer</h1>
        <button onClick={() => setShowCreate(!showCreate)} className="bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg px-3 py-1.5 text-sm transition-colors">
          {showCreate ? 'Cancel' : '+ Enqueue Job'}
        </button>
      </div>

      <div className="flex gap-3 mb-4">
        <select value={queueId} onChange={(e) => { setQueueId(e.target.value); setPage(0); }}
                className="input">
          {queues.map((q) => <option key={q.id} value={q.id}>{q.name}</option>)}
        </select>
        <select value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}
                className="input">
          {STATUSES.map((s) => <option key={s} value={s}>{s || 'All statuses'}</option>)}
        </select>
      </div>

      {showCreate && (
        <form onSubmit={createJob} className="card mb-6 grid grid-cols-3 gap-3">
          <label className="text-xs text-slate-500">
            Handler
            <input required value={form.handler} onChange={(e) => setForm({ ...form, handler: e.target.value })}
                   className="input w-full mt-1" />
          </label>
          <label className="text-xs text-slate-500">
            Type
            <select value={form.jobType} onChange={(e) => setForm({ ...form, jobType: e.target.value })}
                    className="input w-full mt-1">
              <option value="IMMEDIATE">Immediate</option>
              <option value="DELAYED">Delayed</option>
              <option value="SCHEDULED">Scheduled (at time)</option>
              <option value="RECURRING">Recurring (cron)</option>
            </select>
          </label>
          <label className="text-xs text-slate-500">
            Max attempts
            <input type="number" min="1" value={form.maxAttempts} onChange={(e) => setForm({ ...form, maxAttempts: e.target.value })}
                   className="input w-full mt-1" />
          </label>

          {form.jobType === 'DELAYED' && (
            <label className="text-xs text-slate-500">
              Delay (ms)
              <input type="number" value={form.delayMs} onChange={(e) => setForm({ ...form, delayMs: e.target.value })}
                     className="input w-full mt-1" />
            </label>
          )}
          {form.jobType === 'SCHEDULED' && (
            <label className="text-xs text-slate-500">
              Run at
              <input type="datetime-local" value={form.runAt} onChange={(e) => setForm({ ...form, runAt: e.target.value })}
                     className="input w-full mt-1" />
            </label>
          )}
          {form.jobType === 'RECURRING' && (
            <label className="text-xs text-slate-500">
              Cron expression
              <input placeholder="0 9 * * 1" value={form.cronExpression} onChange={(e) => setForm({ ...form, cronExpression: e.target.value })}
                     className="input w-full mt-1" />
            </label>
          )}

          <label className="text-xs text-slate-500 col-span-3">
            Payload (JSON)
            <textarea rows={3} value={form.payload} onChange={(e) => setForm({ ...form, payload: e.target.value })}
                      className="input w-full mt-1 font-mono" />
          </label>
          <button className="bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg px-3 py-2 text-sm col-span-3 transition-colors">Enqueue</button>
        </form>
      )}

      <div className="card p-0 overflow-hidden">
        <table className="w-full text-sm">
          <thead className="bg-slate-50 text-slate-500 text-xs uppercase border-b border-slate-200">
            <tr>
              <th className="text-left px-4 py-3">ID</th>
              <th className="text-left px-4 py-3">Handler</th>
              <th className="text-left px-4 py-3">Type</th>
              <th className="text-left px-4 py-3">Status</th>
              <th className="text-left px-4 py-3">Attempts</th>
              <th className="text-left px-4 py-3">Run At</th>
            </tr>
          </thead>
          <tbody>
            {jobsPage.content?.map((j) => (
              <tr key={j.id} className="border-t border-slate-100 hover:bg-slate-50/60 cursor-pointer" onClick={() => setSelected(j)}>
                <td className="px-4 py-3 text-slate-500">#{j.id}</td>
                <td className="px-4 py-3 font-medium text-slate-900">{j.handler}</td>
                <td className="px-4 py-3 text-slate-500">{j.jobType}</td>
                <td className="px-4 py-3"><JobStatusBadge status={j.status} /></td>
                <td className="px-4 py-3 text-slate-700">{j.attemptCount}/{j.maxAttempts}</td>
                <td className="px-4 py-3 text-slate-500">{j.runAt ? new Date(j.runAt).toLocaleString() : '–'}</td>
              </tr>
            ))}
            {(!jobsPage.content || jobsPage.content.length === 0) && (
              <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-500">No jobs found.</td></tr>
            )}
          </tbody>
        </table>
      </div>

      {jobsPage.totalPages > 1 && (
        <div className="flex gap-2 mt-4">
          <button disabled={page === 0} onClick={() => setPage(page - 1)}
                  className="text-xs px-3 py-1.5 rounded-lg bg-white border border-slate-300 text-slate-700 hover:bg-slate-50 disabled:opacity-40">Prev</button>
          <span className="text-xs text-slate-500 self-center">Page {page + 1} of {jobsPage.totalPages}</span>
          <button disabled={page + 1 >= jobsPage.totalPages} onClick={() => setPage(page + 1)}
                  className="text-xs px-3 py-1.5 rounded-lg bg-white border border-slate-300 text-slate-700 hover:bg-slate-50 disabled:opacity-40">Next</button>
        </div>
      )}

      {selected && (
        <div className="fixed inset-0 bg-slate-900/40 flex items-center justify-center z-50" onClick={() => setSelected(null)}>
          <div className="card w-full max-w-lg" onClick={(e) => e.stopPropagation()}>
            <div className="flex justify-between items-start mb-3">
              <h3 className="font-semibold text-slate-900">Job #{selected.id}</h3>
              <JobStatusBadge status={selected.status} />
            </div>
            <div className="text-sm space-y-1 text-slate-700">
              <p><span className="text-slate-500">Handler:</span> {selected.handler}</p>
              <p><span className="text-slate-500">Attempts:</span> {selected.attemptCount}/{selected.maxAttempts}</p>
              <p><span className="text-slate-500">Payload:</span> <code className="text-xs bg-slate-100 px-1 py-0.5 rounded">{selected.payload}</code></p>
              {selected.lastError && <p><span className="text-slate-500">Last error:</span> {selected.lastError}</p>}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
