import React from 'react';

const STYLES = {
  QUEUED: 'bg-slate-100 text-slate-600',
  SCHEDULED: 'bg-sky-100 text-sky-700',
  CLAIMED: 'bg-amber-100 text-amber-700',
  RUNNING: 'bg-indigo-100 text-indigo-700',
  COMPLETED: 'bg-emerald-100 text-emerald-700',
  FAILED: 'bg-orange-100 text-orange-700',
  DEAD_LETTERED: 'bg-red-100 text-red-700',
  CANCELLED: 'bg-slate-100 text-slate-400',
};

export default function JobStatusBadge({ status }) {
  return <span className={`badge ${STYLES[status] || 'bg-slate-100 text-slate-600'}`}>{status}</span>;
}
