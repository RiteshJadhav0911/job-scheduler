import React, { useState, useEffect } from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import Sidebar from './components/Sidebar.jsx';
import Login from './pages/Login.jsx';
import Dashboard from './pages/Dashboard.jsx';
import Queues from './pages/Queues.jsx';
import JobExplorer from './pages/JobExplorer.jsx';
import Workers from './pages/Workers.jsx';

export default function App() {
  const [token, setToken] = useState(localStorage.getItem('token'));
  const [projectId, setProjectId] = useState(localStorage.getItem('projectId'));

  useEffect(() => {
    const onStorage = () => setToken(localStorage.getItem('token'));
    window.addEventListener('storage', onStorage);
    return () => window.removeEventListener('storage', onStorage);
  }, []);

  if (!token) {
    return <Login onLogin={(t) => { localStorage.setItem('token', t); setToken(t); }} />;
  }

  return (
    <div className="flex min-h-screen">
      <Sidebar onLogout={() => { localStorage.clear(); setToken(null); }} />
      <main className="flex-1 p-8 overflow-y-auto">
        <Routes>
          <Route path="/" element={<Dashboard projectId={projectId} setProjectId={setProjectId} />} />
          <Route path="/queues" element={<Queues projectId={projectId} />} />
          <Route path="/jobs" element={<JobExplorer projectId={projectId} />} />
          <Route path="/workers" element={<Workers projectId={projectId} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </div>
  );
}
