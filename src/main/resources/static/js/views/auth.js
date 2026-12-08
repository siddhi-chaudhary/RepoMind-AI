import { api, resetCsrf } from '../api.js';
import { h, form, field, card, toast } from '../ui.js';

export function login() {
  return h('div', { class: 'auth' }, h('div', { class: 'brand' }, 'RepoMind ', h('span', {}, 'AI')), card('Sign in',
    form(async data => {
      await api('/api/auth/login', { method: 'POST', body: data });
      resetCsrf();
      location.hash = '#/dashboard';
    },
      field('Email', 'email', { type: 'email', required: true, autocomplete: 'username' }),
      field('Password', 'password', { type: 'password', required: true, autocomplete: 'current-password' }),
      h('button', { class: 'primary' }, 'Sign in')),
    h('p', {}, 'No account? ', h('a', { href: '#/register' }, 'Create one'))));
}

export function register() {
  return h('div', { class: 'auth' }, h('div', { class: 'brand' }, 'RepoMind ', h('span', {}, 'AI')), card('Create account',
    form(async data => {
      if (data.password !== data.confirmPassword) throw new Error('Passwords do not match');
      await api('/api/auth/register', { method: 'POST', body: data });
      toast('Account created. Sign in to continue.');
      location.hash = '#/login';
    },
      field('Full name', 'fullName', { required: true, maxlength: 120 }),
      field('Email', 'email', { type: 'email', required: true }),
      field('Password (8 characters or more)', 'password', { type: 'password', required: true, minlength: 8, maxlength: 72 }),
      field('Confirm password', 'confirmPassword', { type: 'password', required: true }),
      h('button', { class: 'primary' }, 'Create account')),
    h('p', {}, 'Already registered? ', h('a', { href: '#/login' }, 'Sign in'))));
}
