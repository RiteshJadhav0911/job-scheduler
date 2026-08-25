import React from 'react';
import { NavLink } from 'react-router-dom';

const links = [
  { to: '/', label: 'Dashboard', icon: '\u25A6' },
  { to: '/queues', label: 'Queues', icon: '\u2261' },
  { to: '/jobs', label: 'Job Explorer', icon: '\u2318' },
  { to: '/workers', label: 'Workers', icon: '\u26A1' },
];

export default function Sidebar({ onLogout }) {
  return (
    <aside className="w-60 shrink-0 bg-white border-r border-slate-200 flex flex-col p-5">
      <div className="text-lg font-semibold mb-8 tracking-tight text-slate-900">
        <span className="text-indigo-600">Job</span>Scheduler
      </div>
      <nav className="flex flex-col gap-1 flex-1">
        {links.map((l) => (
          <NavLink
            key={l.to}
            to={l.to}
            className={({ isActive }) =>
              `flex items-center gap-3 px-3 py-2 rounded-lg text-sm transition-colors ${
                isActive ? 'bg-indigo-50 text-indigo-700 font-medium' : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
              }`
            }
          >
            <span>{l.icon}</span> {l.label}
          </NavLink>
        ))}
      </nav>
      <button
        onClick={onLogout}
        className="text-xs text-slate-500 hover:text-slate-800 text-left px-3 py-2"
      >
        Sign out
      </button>
    </aside>
  );
}
