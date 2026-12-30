// What every page needs: sending requests, knowing who is signed in, and showing lists and messages.
// Import only what you use: import { openPage, api } from '/shared/app.js';
//
// Show data with textContent, never with innerHTML. Otherwise a name that contains code would run.

import { MENU } from '/shared/menu.js';

const TOKEN = 'mediconnect-token';
const NOTICE = 'mediconnect-notice';
const SIGN_IN = '/user/sign-in.html';
const HOME = '/home.html';

// ---------- Requests ----------

/**
 * Sends a request and returns the answer. It adds the sign-in token. When something is wrong, it throws an
 * Error with the message from the server, ready to show, and its code, such as 'CONFLICT'.
 *
 *   const doctors = await api('GET', '/api/doctors');
 *   await api('POST', '/api/doctors/7/leaves', { startDate: '2026-12-14' });
 */
export async function api(method, address, body, { download = false } = {}) {
  const token = sessionStorage.getItem(TOKEN);
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  let response;
  try {
    response = await fetch(address, { method, headers, body: body && JSON.stringify(body) });
  } catch {
    throw new Error('MediConnect cannot be reached. Check that it is running, then try again.');
  }
  if (response.ok) {
    if (response.status === 204) return null;
    return download ? response.blob() : response.json();
  }

  const problem = await response.json().catch(() => ({}));
  if (response.status === 401 && token) {
    leave('Please sign in again.');
  }
  const error = new Error(problem.message ?? 'Something went wrong. Please try again.');
  throw Object.assign(error, { code: problem.code });
}

// ---------- Signing in and out ----------

/** Remembers the token until the tab is closed, so you can use two accounts in two tabs. */
export function enter(token) {
  sessionStorage.setItem(TOKEN, token);
  location.replace(HOME);
}

/** Goes to the sign-in page, which shows the notice. */
export function leave(notice) {
  sessionStorage.removeItem(TOKEN);
  if (notice) sessionStorage.setItem(NOTICE, notice);
  location.replace(SIGN_IN);
}

/** The notice from leave(), once. */
export function takeNotice() {
  const notice = sessionStorage.getItem(NOTICE);
  sessionStorage.removeItem(NOTICE);
  return notice;
}

export const isSignedIn = () => sessionStorage.getItem(TOKEN) !== null;

/**
 * Call this first in the script of every page that needs a sign-in. It checks who is signed in, shows the
 * menu and then the page, and returns the account. Give the roles that may open the page:
 *
 *   const me = await openPage('PATIENT');
 *
 * Put `hidden` on <main>, so nothing shows before the check.
 */
export async function openPage(...roles) {
  if (!isSignedIn()) {
    leave();
    return new Promise(() => {}); // The browser is already going to another page, so stop here.
  }
  const main = document.querySelector('main');
  let me;
  try {
    me = await api('GET', '/api/users/me');
  } catch (problem) {
    if (isSignedIn()) {
      main.replaceChildren(message(problem.message, 'error'));
      main.hidden = false;
    }
    return new Promise(() => {});
  }
  if (roles.length > 0 && !roles.includes(me.role)) {
    location.replace(HOME);
    return new Promise(() => {});
  }
  showMenu(me);
  main.hidden = false;
  return me;
}

// After signing out, the Back button can show a page from memory. Loading it again checks the sign-in.
window.addEventListener('pageshow', (event) => {
  if (event.persisted) location.reload();
});

// ---------- The menu ----------

export const menuFor = (role) => MENU.filter((item) => item.roles.includes(role));

function showMenu(me) {
  const links = menuFor(me.role).map((item) => {
    const link = element('a', { href: item.address }, item.label);
    if (item.address === location.pathname) link.setAttribute('aria-current', 'page');
    return element('li', {}, link);
  });
  const signOut = element('button', { type: 'button', className: 'quiet' }, 'Sign out');
  signOut.addEventListener('click', async () => {
    signOut.disabled = true;
    await api('POST', '/api/auth/sign-out').catch(() => {}); // Leave this page even if the server is off.
    leave('You are signed out.');
  });
  const button = element('button', { type: 'button', className: 'menu-button quiet' }, 'Menu');
  const menu = element(
    'header',
    { className: 'menu' },
    element('a', { className: 'brand', href: HOME }, element('img', { src: '/shared/logo.svg', alt: '' }), 'MediConnect'),
    button,
    element(
      'div',
      { className: 'menu-panel' },
      element('nav', { ariaLabel: 'Main menu' }, element('ul', {}, ...links)),
      element(
        'div',
        { className: 'who' },
        element('div', {}, element('strong', { id: 'my-name' }, me.name), element('span', { className: 'muted' }, words(me.role))),
        signOut,
      ),
    ),
  );
  button.setAttribute('aria-expanded', 'false');
  button.addEventListener('click', () => {
    button.setAttribute('aria-expanded', String(menu.toggleAttribute('data-open')));
  });
  document.body.classList.add('with-menu');
  document.body.prepend(menu);
}

// ---------- Forms and dialogs ----------

/**
 * What is wrong with a field, or null. The rules are in the HTML: required, pattern, min and max. When one of
 * the last three is broken, the message is in data-error.
 */
function problemWith(field) {
  if (!field.willValidate) return null; // Such as a button, or a field in a section that is off.
  if (field.required && field.value.trim() === '') {
    return `Please enter the ${field.labels[0].textContent.toLowerCase()}.`;
  }
  const { patternMismatch, rangeOverflow, rangeUnderflow } = field.validity;
  return patternMismatch || rangeOverflow || rangeUnderflow ? field.dataset.error : null;
}

/** Shows the text under the field, and links it for screen readers. No text removes it. */
function showFieldError(field, text) {
  const id = `${field.id}-error`;
  document.getElementById(id)?.remove();
  const helpTexts = (field.getAttribute('aria-describedby') ?? '').split(' ').filter((help) => help && help !== id);
  if (text) {
    field.after(element('small', { id, className: 'error' }, text));
    helpTexts.unshift(id);
    field.setAttribute('aria-invalid', 'true');
  } else {
    field.removeAttribute('aria-invalid');
  }
  if (helpTexts.length > 0) field.setAttribute('aria-describedby', helpTexts.join(' '));
  else field.removeAttribute('aria-describedby');
}

/** Shows every wrong field at once and goes to the first one. Returns true when nothing is wrong. */
function checkFields(form) {
  const fields = [...form.elements].filter((field) => field.willValidate && field.id);
  fields.forEach((field) => showFieldError(field, problemWith(field)));
  const wrong = fields.filter(problemWith);
  wrong[0]?.focus();
  return wrong.length === 0;
}

/**
 * Runs the action with what was typed when the form is sent. While it runs, the buttons are off, so nothing
 * is sent twice. An error is shown in the form, and what was typed stays.
 *
 * Fields that break a rule in the HTML, such as required, get an error under them and nothing is sent. The
 * server must still check everything itself.
 */
export function onSubmit(form, action) {
  form.addEventListener('input', ({ target }) => {
    if (target.hasAttribute('aria-invalid')) showFieldError(target, null);
  });
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const buttons = [...form.querySelectorAll('button')];
    const typed = Object.fromEntries(new FormData(form));
    showMessage(form, null);
    if (!checkFields(form)) return;
    buttons.forEach((button) => (button.disabled = true));
    try {
      await action(typed);
    } catch (problem) {
      showMessage(form, problem.message, 'error');
    } finally {
      buttons.forEach((button) => (button.disabled = false));
    }
  });
}

/** Opens a <dialog> that has a form in it. The action runs when the form is sent, then the dialog closes. */
export function setUpDialog(dialog, action) {
  const form = dialog.querySelector('form');
  let about;
  onSubmit(form, async (typed) => {
    await action(typed, about);
    dialog.close();
  });
  dialog.querySelector('[data-cancel]').addEventListener('click', () => dialog.close());
  return (subject) => {
    about = subject;
    form.reset();
    [...form.elements].forEach((field) => showFieldError(field, null));
    showMessage(form, null);
    dialog.showModal();
  };
}

// ---------- Showing things ----------

/** Makes an HTML element. Text is always shown as text, even when it looks like HTML. */
export function element(tag, properties = {}, ...children) {
  const made = Object.assign(document.createElement(tag), properties);
  made.append(...children);
  return made;
}

function message(text, kind) {
  const box = element('p', { className: 'message', role: kind === 'error' ? 'alert' : 'status' }, text);
  box.dataset.kind = kind;
  return box;
}

/** Shows a message at the top of a form or the page. The kind is 'error' or 'success'. No text removes it. */
export function showMessage(place, text, kind = 'success') {
  place.querySelector(':scope > .message')?.remove();
  if (!text) return;
  const box = message(text, kind);
  const heading = place.querySelector(':scope > h1, :scope > h2, :scope > .toolbar');
  if (heading) heading.after(box);
  else place.prepend(box);
  box.scrollIntoView({ block: 'nearest' });
}

/**
 * Shows a list as a table. Each column has a label, and a show function that returns text or an element.
 *
 *   showTable(place, leaves, [{ label: 'From', show: (leave) => date(leave.startDate) }], 'No leave yet.');
 */
export function showTable(place, rows, columns, whenEmpty) {
  if (rows.length === 0) {
    place.replaceChildren(element('p', { className: 'empty' }, whenEmpty));
    return;
  }
  // The roles keep this a table for screen readers on a phone, where the rows look like cards.
  const cells = (row) =>
    columns.map((column) => {
      const cell = element('td', { role: 'cell' }, column.show(row) ?? '');
      cell.dataset.label = column.label;
      return cell;
    });
  const head = columns.map((column) => element('th', { scope: 'col', role: 'columnheader' }, column.label));
  place.replaceChildren(
    element(
      'table',
      { role: 'table' },
      element('thead', { role: 'rowgroup' }, element('tr', { role: 'row' }, ...head)),
      element('tbody', { role: 'rowgroup' }, ...rows.map((row) => element('tr', { role: 'row' }, ...cells(row)))),
    ),
  );
}

const GOOD = ['ACTIVE'];
const WAITING = ['PENDING'];
const BAD = ['REJECTED', 'DEACTIVATED', 'REMOVED'];

/** A coloured label for a status. Add the status of your module to one of the lists above. */
export function badge(status) {
  const label = element('span', { className: 'badge' }, words(status));
  if (GOOD.includes(status)) label.dataset.kind = 'good';
  if (WAITING.includes(status)) label.dataset.kind = 'waiting';
  if (BAD.includes(status)) label.dataset.kind = 'bad';
  return label;
}

/** PENDING becomes "Pending", and NO_SHOW becomes "No show". */
export function words(code) {
  const text = (code ?? '').toLowerCase().replaceAll('_', ' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** 2026-12-14 becomes "14 Dec 2026". */
export function date(text) {
  if (!text) return '';
  const [year, month, day] = text.split('-').map(Number);
  return new Date(year, month - 1, day).toLocaleDateString('en-MY', { day: 'numeric', month: 'short', year: 'numeric' });
}

/** Today as 2026-12-14, in the time zone of this computer. */
export function today() {
  const now = new Date();
  return [now.getFullYear(), now.getMonth() + 1, now.getDate()].map((part) => String(part).padStart(2, '0')).join('-');
}

/** How old someone is today. */
export function age(dateOfBirth) {
  if (!dateOfBirth) return '';
  const [year, month, day] = dateOfBirth.split('-').map(Number);
  const [thisYear, thisMonth, thisDay] = today().split('-').map(Number);
  const birthdayPassed = thisMonth > month || (thisMonth === month && thisDay >= day);
  return String(thisYear - year - (birthdayPassed ? 0 : 1));
}
