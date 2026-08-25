import React from 'react';

export default function StatCard({ label, value, accent = 'text-slate-900' }) {
  return (
    <div className="card">
      <div className="text-xs uppercase tracking-wide text-slate-500 mb-2">{label}</div>
      <div className={`text-3xl font-semibold ${accent}`}>{value}</div>
    </div>
  );
}
