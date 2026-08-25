import React, { useState } from 'react';
import { api } from '../api/client.js';

export default function Login({ onLogin }) {
  const [mode, setMode] = useState('login');
  const [form, setForm] = useState({ email: '', password: '', fullName: '', organizationName: '' });
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const res = mode === 'login' ? await api.login(form) : await api.register(form);
      onLogin(res.token);
    } catch (err) {
      setError(err.message || 'Something went wrong');
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="min-h-screen flex items-center justify-center bg-slate-50">
      <form onSubmit={submit} className="card w-full max-w-sm">
        <h1 className="text-xl font-semibold mb-1 text-slate-900">
          <span className="text-indigo-600">Job</span>Scheduler
        </h1>
        <p className="text-sm text-slate-500 mb-6">
          {mode === 'login' ? 'Sign in to your workspace' : 'Create a new workspace'}
        </p>

        {mode === 'register' && (
          <>
            <Field label="Organization name" value={form.organizationName}
                   onChange={(v) => setForm({ ...form, organizationName: v })} />
            <Field label="Full name" value={form.fullName}
                   onChange={(v) => setForm({ ...form, fullName: v })} />
          </>
        )}
        <Field label="Email" type="email" value={form.email} onChange={(v) => setForm({ ...form, email: v })} />
        <Field label="Password" type="password" value={form.password} onChange={(v) => setForm({ ...form, password: v })} />

        {error && <p className="text-sm text-red-600 mb-3">{error}</p>}

        <button
          type="submit"
          disabled={loading}
          className="w-full bg-indigo-600 hover:bg-indigo-700 text-white transition-colors rounded-lg py-2 text-sm font-medium mt-2 disabled:opacity-50"
        >
          {loading ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create workspace'}
        </button>

        <button
          type="button"
          onClick={() => setMode(mode === 'login' ? 'register' : 'login')}
          className="w-full text-xs text-slate-500 hover:text-slate-800 mt-4"
        >
          {mode === 'login' ? "Don't have a workspace? Register" : 'Already have an account? Sign in'}
        </button>
      </form>
    </div>
  );
}

function Field({ label, value, onChange, type = 'text' }) {
  return (
    <label className="block mb-3">
      <span className="text-xs text-slate-500">{label}</span>
      <input
        type={type}
        required
        value={value}
        onChange={(e) => onChange(e.target.value)}
        className="input w-full mt-1"
      />
    </label>
  );
}
