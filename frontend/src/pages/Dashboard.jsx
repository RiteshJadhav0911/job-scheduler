import React, { useEffect, useState } from 'react';
import { api } from '../api/client.js';
import StatCard from '../components/StatCard.jsx';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts';

export default function Dashboard({ projectId, setProjectId }) {
  const [projects, setProjects] = useState([]);
  const [metrics, setMetrics] = useState(null);
  const [newProjectName, setNewProjectName] = useState('');

  useEffect(() => {
    api.listProjects().then((ps) => {
      setProjects(ps);
      if (!projectId && ps.length > 0) selectProject(ps[0].id);
    });
  }, []);

  useEffect(() => {
    if (!projectId) return;
    const load = () => api.dashboardMetrics(projectId).then(setMetrics).catch(() => {});
    load();
    const interval = setInterval(load, 5000);
    return () => clearInterval(interval);
  }, [projectId]);

  function selectProject(id) {
    localStorage.setItem('projectId', id);
    setProjectId(String(id));
  }

  async function createProject(e) {
    e.preventDefault();
    if (!newProjectName.trim()) return;
    const project = await api.createProject({ name: newProjectName, description: '' });
    setProjects([...projects, project]);
    setNewProjectName('');
    selectProject(project.id);
  }

  const chartData = metrics?.queueStats.map((q) => ({
    name: q.name,
    Queued: q.queued,
    Running: q.running,
    Completed: q.completed,
    Failed: q.failed,
  })) || [];

  return (
    <div>
      <div className="flex items-center justify-between mb-6">
        <h1 className="text-2xl font-semibold text-slate-900">Dashboard</h1>
        <div className="flex items-center gap-2">
          <select
            value={projectId || ''}
            onChange={(e) => selectProject(e.target.value)}
            className="input"
          >
            <option value="" disabled>Select project</option>
            {projects.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
          </select>
          <form onSubmit={createProject} className="flex gap-2">
            <input
              value={newProjectName}
              onChange={(e) => setNewProjectName(e.target.value)}
              placeholder="New project name"
              className="input w-40"
            />
            <button className="bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg px-3 py-1.5 text-sm transition-colors">+ Create</button>
          </form>
        </div>
      </div>

      {!projectId && <p className="text-slate-500 text-sm">Create or select a project to see metrics.</p>}

      {metrics && (
        <>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4 mb-6">
            <StatCard label="Total Jobs" value={metrics.totalJobs} />
            <StatCard label="Completed" value={metrics.completedJobs} accent="text-emerald-600" />
            <StatCard label="Failed" value={metrics.failedJobs} accent="text-orange-600" />
            <StatCard label="Dead Lettered" value={metrics.deadLetteredJobs} accent="text-red-600" />
          </div>
          <div className="grid grid-cols-2 gap-4 mb-6">
            <StatCard label="Online Workers" value={`${metrics.onlineWorkers} / ${metrics.totalWorkers}`} accent="text-indigo-600" />
            <StatCard label="Queues" value={metrics.queueStats.length} />
          </div>

          <div className="card">
            <h2 className="text-sm font-medium text-slate-500 mb-4">Job Status by Queue</h2>
            <ResponsiveContainer width="100%" height={280}>
              <BarChart data={chartData}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                <XAxis dataKey="name" stroke="#64748b" fontSize={12} />
                <YAxis stroke="#64748b" fontSize={12} />
                <Tooltip contentStyle={{ background: '#ffffff', border: '1px solid #e2e8f0', borderRadius: 8 }} />
                <Bar dataKey="Queued" stackId="a" fill="#94a3b8" />
                <Bar dataKey="Running" stackId="a" fill="#6366f1" />
                <Bar dataKey="Completed" stackId="a" fill="#10b981" />
                <Bar dataKey="Failed" stackId="a" fill="#f97316" />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </>
      )}
    </div>
  );
}
