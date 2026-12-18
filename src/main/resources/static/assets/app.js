'use strict';

/* ==========================================================================
   Aastha banking console — zero-build client for the ledger API.
   ========================================================================== */

const API = '/api/v1';

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => Array.from(root.querySelectorAll(selector));

const ESCAPES = { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' };
const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (char) => ESCAPES[char]);

/* ── Icons ─────────────────────────────────────────────────────────────── */

const ICONS = {
	grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
	wallet: '<path d="M20 7H5a2 2 0 0 1 0-4h12v4"/><path d="M3 5v13a2 2 0 0 0 2 2h15V7H5"/><path d="M16 12h.01"/>',
	transfer: '<path d="M4 7h13"/><path d="m14 4 3 3-3 3"/><path d="M20 17H7"/><path d="m10 14-3 3 3 3"/>',
	users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
	book: '<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/>',
	chart: '<path d="M3 3v18h18"/><path d="M7 16v-5"/><path d="M12 16V8"/><path d="M17 16v-3"/>',
	terminal: '<path d="m4 17 6-6-6-6"/><path d="M12 19h8"/>',
	plus: '<path d="M12 5v14"/><path d="M5 12h14"/>',
	refresh: '<path d="M21 12a9 9 0 1 1-2.64-6.36"/><path d="M21 3v6h-6"/>',
	'arrow-right': '<path d="M5 12h14"/><path d="m13 6 6 6-6 6"/>',
	'arrow-left': '<path d="M19 12H5"/><path d="m11 18-6-6 6-6"/>',
	chevron: '<path d="m9 6 6 6-6 6"/>',
	search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
	sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.42 1.42M17.66 17.66l1.41 1.41M2 12h2M20 12h2M4.93 19.07l1.42-1.42M17.66 6.34l1.41-1.41"/>',
	moon: '<path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z"/>',
	check: '<path d="m5 12 4.5 4.5L19 7"/>',
	alert: '<circle cx="12" cy="12" r="9"/><path d="M12 8v4"/><path d="M12 16h.01"/>',
	deposit: '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M4 21h16"/>',
	withdraw: '<path d="M12 21V9"/><path d="m7 14 5-5 5 5"/><path d="M4 3h16"/>',
	copy: '<rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>',
	x: '<path d="m6 6 12 12"/><path d="m18 6-12 12"/>',
	shield: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>',
	lock: '<rect x="4" y="10" width="16" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/>',
	layers: '<path d="m12 2 9 5-9 5-9-5 9-5z"/><path d="m3 12 9 5 9-5"/><path d="m3 17 9 5 9-5"/>',
	bank: '<path d="M3 10h18"/><path d="m12 3 9 5H3l9-5z"/><path d="M5 10v8M9.5 10v8M14.5 10v8M19 10v8"/><path d="M3 21h18"/>',
	sparkles: '<path d="m12 3 1.6 4.4L18 9l-4.4 1.6L12 15l-1.6-4.4L6 9l4.4-1.6L12 3z"/><path d="M18 14l.8 2.2L21 17l-2.2.8L18 20l-.8-2.2L15 17l2.2-.8L18 14z"/>',
	download: '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M4 21h16"/>',
	clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
	undo: '<path d="M9 14 4 9l5-5"/><path d="M4 9h10a6 6 0 0 1 0 12h-3"/>',
	sliders: '<path d="M4 21v-7"/><path d="M4 10V3"/><path d="M12 21v-9"/><path d="M12 8V3"/><path d="M20 21v-5"/><path d="M20 12V3"/><path d="M1 14h6"/><path d="M9 8h6"/><path d="M17 16h6"/>',
	dot: '<circle cx="12" cy="12" r="2"/>'
};

function icon(name, className = '') {
	const body = ICONS[name] || ICONS.dot;
	return `<svg class="icon ${className}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${body}</svg>`;
}

/* ── Formatting ────────────────────────────────────────────────────────── */

function money(value, currency = 'INR', digits = 2) {
	const amount = Number(value);
	const safe = Number.isFinite(amount) ? amount : 0;
	try {
		return new Intl.NumberFormat('en-IN', {
			style: 'currency',
			currency,
			minimumFractionDigits: digits,
			maximumFractionDigits: digits
		}).format(safe);
	} catch {
		return `${currency} ${safe.toFixed(digits)}`;
	}
}

function moneyStat(value, currency = 'INR') {
	const amount = Number(value) || 0;
	return money(amount, currency, Number.isInteger(amount) ? 0 : 2);
}

function formatDate(iso, withTime = false) {
	if (!iso) return '—';
	const date = new Date(iso);
	if (Number.isNaN(date.getTime())) return '—';
	return new Intl.DateTimeFormat('en-IN', withTime
		? { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }
		: { day: '2-digit', month: 'short', year: 'numeric' }).format(date);
}

function plural(count, one, many) {
	return `${count} ${count === 1 ? one : (many || `${one}s`)}`;
}

function initials(name) {
	return String(name || '?')
		.split(/\s+/)
		.filter(Boolean)
		.slice(0, 2)
		.map((part) => part.charAt(0).toUpperCase())
		.join('') || '?';
}

function errorText(error) {
	const fieldMessages = error?.problem?.errors ? Object.values(error.problem.errors) : [];
	if (fieldMessages.length) return fieldMessages.join(' · ');
	return error?.message || 'Request failed.';
}

function errorWithCode(error) {
	const text = errorText(error);
	return error?.code ? `${text} (${error.code})` : text;
}

/* ── State & API ───────────────────────────────────────────────────────── */

const state = {
	theme: 'light',
	customers: [],
	accounts: [],
	journal: [],
	gl: [],
	trial: null,
	health: null,
	loading: true,
	error: null,
	statement: null,
	statementId: null,
	holds: [],
	holdsId: null,
	accruals: [],
	lastTransfer: null,
	ledgerTab: 'journal',
	openEntry: null,
	accountQuery: '',
	authRequired: false,
	user: null
};

async function api(path, { method = 'GET', body, headers = {}, handleAuth = true } = {}) {
	const response = await fetch(`${API}${path}`, {
		method,
		credentials: 'same-origin',
		headers: { ...(body ? { 'Content-Type': 'application/json' } : {}), ...headers },
		body: body ? JSON.stringify(body) : undefined
	});
	const text = await response.text();
	let data = null;
	if (text) {
		try {
			data = JSON.parse(text);
		} catch {
			data = null;
		}
	}
	if (!response.ok) {
		const error = new Error(data?.detail || data?.title || `Request failed with status ${response.status}`);
		error.status = response.status;
		error.code = data?.code;
		error.problem = data;
		if (response.status === 401 && handleAuth && state.authRequired) {
			state.user = null;
			updateOperatorChip();
			showSignIn('Your session has ended. Sign in again.');
		}
		throw error;
	}
	return { data, status: response.status };
}

/* ── Sign-in (cookie session backed by the users table) ──────────────── */

const AUTH_USER_STORAGE = 'aastha.user';

function roleLabel(role) {
	const labels = { ADMIN: 'Administrator', TELLER: 'Teller', AUDITOR: 'Auditor' };
	return labels[role] || role || '';
}

function updateOperatorChip() {
	const chip = $('#operator-chip');
	if (!chip) return;
	const user = state.user;
	chip.hidden = !user;
	if (!user) return;
	$('#operator-name').textContent = user.username;
	$('#operator-role').textContent = roleLabel(user.role);
	$('#operator-initial').textContent = String(user.username || '?').charAt(0).toUpperCase();
	document.body.dataset.role = user.role || '';
}

function showAuthError(message, tone = 'error') {
	const box = $('#auth-error');
	if (!box) return;
	box.textContent = message || '';
	box.classList.toggle('is-info', tone === 'info');
	box.hidden = !message;
}

function showSignIn(message = '', tone = 'error') {
	state.user = null;
	updateOperatorChip();
	document.querySelector('.shell')?.setAttribute('hidden', '');
	$('#sign-out')?.setAttribute('hidden', '');
	const screen = $('#auth-screen');
	if (!screen) return;
	screen.hidden = false;
	showAuthError(message, tone);
	const pass = $('#auth-pass');
	if (pass) pass.value = '';
	const user = $('#auth-user');
	requestAnimationFrame(() => (user && user.value ? pass : user)?.focus());
}

function hideSignIn() {
	$('#auth-screen')?.setAttribute('hidden', '');
	document.querySelector('.shell')?.removeAttribute('hidden');
	$('#sign-out')?.removeAttribute('hidden');
	updateOperatorChip();
	showAuthError('');
}

async function submitSignIn(event) {
	event.preventDefault();
	const userInput = $('#auth-user');
	const passInput = $('#auth-pass');
	const button = $('#auth-submit');
	const username = userInput?.value.trim() || '';
	const password = passInput?.value || '';
	if (!username || !password) {
		showAuthError('Enter both username and password.');
		return;
	}
	button.disabled = true;
	button.textContent = 'Signing in…';
	try {
		const result = await api('/auth/login', {
			method: 'POST',
			body: { username, password },
			handleAuth: false
		});
		state.user = result.data?.user || null;
		localStorage.setItem(AUTH_USER_STORAGE, username);
		hideSignIn();
		await refresh({ quiet: true });
	} catch (error) {
		state.user = null;
		showAuthError(error.status === 401
			? 'Wrong username or password. Try again.'
			: errorText(error));
		passInput?.focus();
		passInput?.select();
	} finally {
		button.disabled = false;
		button.textContent = 'Sign in';
	}
}

async function signOut() {
	try {
		await api('/auth/logout', { method: 'POST', handleAuth: false });
	} catch {
		// The session is cleared locally even if the server is unreachable.
	}
	state.user = null;
	state.customers = [];
	state.accounts = [];
	state.journal = [];
	state.gl = [];
	state.trial = null;
	state.health = null;
	state.statement = null;
	state.statementId = null;
	state.holds = [];
	state.holdsId = null;
	state.accruals = [];
	state.lastTransfer = null;
	state.loading = true;
	showSignIn('Signed out.', 'info');
}

const safeGet = (path, fallback) => api(path).then((result) => result.data).catch(() => fallback);

async function loadCore() {
	const [customers, accounts, journal, trial, gl, health, accruals] = await Promise.all([
		safeGet('/customers', []),
		safeGet('/accounts', []),
		safeGet('/journal-entries?limit=100', []),
		safeGet('/reports/trial-balance', null),
		safeGet('/gl/accounts', []),
		safeGet('/health', null),
		safeGet('/interest/accruals?limit=50', [])
	]);
	state.customers = customers || [];
	state.accounts = accounts || [];
	state.journal = journal || [];
	state.trial = trial || null;
	state.gl = gl || [];
	state.health = health;
	state.accruals = accruals || [];
	state.loading = false;
	updateHealth(health);
}

async function refresh({ quiet = false } = {}) {
	const button = $('[data-action="refresh"]');
	if (button) button.classList.add('is-busy');
	try {
		await loadCore();
		state.error = null;
	} catch (error) {
		state.error = error;
	} finally {
		if (button) button.classList.remove('is-busy');
		state.loading = false;
		render();
		if (!quiet && state.error) toast(errorText(state.error), 'error');
	}
}

/* ── Lookups ───────────────────────────────────────────────────────────── */

const accountById = (id) => state.accounts.find((account) => account.id === id);
const customerById = (id) => state.customers.find((customer) => customer.id === id);

function customerName(id) {
	const customer = customerById(id);
	return customer ? `${customer.firstName} ${customer.lastName}` : 'Unknown customer';
}

function glName(code) {
	const account = state.accounts.find((item) => item.accountNumber === code);
	if (account) return `Customer deposit · ${customerName(account.customerId)}`;
	const gl = state.gl.find((item) => item.code === code);
	return gl ? gl.name : code;
}

function entryAmount(entry) {
	return (entry.lines || [])
		.filter((line) => line.direction === 'DEBIT')
		.reduce((total, line) => total + Number(line.amount || 0), 0);
}

const KIND_LABELS = {
	DEPOSIT: 'Deposit',
	WITHDRAWAL: 'Withdrawal',
	TRANSFER: 'Transfer',
	OPENING: 'Opening',
	REVERSAL: 'Reversal',
	ADJUSTMENT: 'Adjustment',
	FEE: 'Fee',
	INTEREST_ACCRUAL: 'Interest accrual'
};
const KIND_ICONS = {
	DEPOSIT: 'deposit',
	WITHDRAWAL: 'withdraw',
	TRANSFER: 'transfer',
	OPENING: 'bank',
	REVERSAL: 'undo',
	ADJUSTMENT: 'sliders',
	FEE: 'chart',
	INTEREST_ACCRUAL: 'clock'
};
const kindLabel = (kind) => KIND_LABELS[kind] || kind;
const kindIcon = (kind) => KIND_ICONS[kind] || 'dot';

const REASON_LABELS = {
	DUPLICATE_POSTING: 'Duplicate posting',
	WRONG_AMOUNT: 'Wrong amount',
	WRONG_ACCOUNT: 'Wrong account',
	CUSTOMER_REQUEST: 'Customer request',
	SYSTEM_ERROR: 'System error',
	FRAUD_SUSPECTED: 'Fraud suspected',
	OTHER: 'Other'
};
const reasonLabel = (code) => REASON_LABELS[code] || code || '';
const reasonOptions = (selected = '') => Object.keys(REASON_LABELS)
	.map((code) => `<option value="${code}" ${code === selected ? 'selected' : ''}>${esc(REASON_LABELS[code])}</option>`)
	.join('');

function statusPill(status) {
	const tone = status === 'ACTIVE' ? 'ok' : status === 'FROZEN' ? 'warn' : status === 'DORMANT' ? 'indigo' : 'neutral';
	return `<span class="pill ${tone}">${esc(status)}</span>`;
}

/* ── Chrome & routing ──────────────────────────────────────────────────── */

const META = {
	overview: ['Workspace', 'Overview'],
	accounts: ['Money', 'Accounts'],
	account: ['Money', 'Account'],
	transfer: ['Money', 'Transfer'],
	customers: ['Books', 'Customers'],
	ledger: ['Books', 'General ledger'],
	reports: ['Books', 'Trial balance'],
	api: ['Platform', 'API & health']
};

function updateChrome(route) {
	const meta = META[route] || META.overview;
	$('#page-crumb').textContent = meta[0];
	$('#page-title').textContent = meta[1];
	document.title = `${meta[1]} — Aastha`;
	const active = route === 'account' ? 'accounts' : route;
	$$('.nav-link').forEach((link) => link.classList.toggle('is-active', link.dataset.route === active));
}

function updateHealth(health) {
	const chip = $('#health-chip');
	const label = $('#health-label');
	if (!chip || !label) return;
	const healthy = health?.status === 'ok';
	chip.querySelector('.status-dot')?.classList.toggle('offline', !healthy);
	label.textContent = healthy ? 'API healthy' : 'API offline';
}

function hydrateStaticIcons() {
	$$('[data-icon]').forEach((element) => {
		if (element.dataset.hydrated) return;
		element.innerHTML = icon(element.dataset.icon);
		element.dataset.hydrated = '1';
	});
}

function applyTheme() {
	document.documentElement.dataset.theme = state.theme;
	const button = $('#theme-toggle');
	if (button) {
		button.innerHTML = `${icon(state.theme === 'dark' ? 'sun' : 'moon')}<span>${state.theme === 'dark' ? 'Light mode' : 'Dark mode'}</span>`;
	}
}

function toggleTheme() {
	state.theme = state.theme === 'dark' ? 'light' : 'dark';
	localStorage.setItem('aastha.theme', state.theme);
	applyTheme();
}

let renderToken = 0;
let lastHash = null;

async function render() {
	const token = ++renderToken;
	const raw = (location.hash || '#/overview').replace(/^#\/?/, '') || 'overview';
	const [page, param] = raw.split('/');
	const route = page === 'accounts' && param ? 'account' : META[page] ? page : 'overview';
	updateChrome(route);

	const view = $('#view');
	if (!view) return;

	try {
		let html;
		if (state.loading) html = bootMarkup();
		else if (route === 'account') html = await viewAccount(param, token);
		else html = VIEWS[route]();

		if (token !== renderToken) return;
		view.innerHTML = html;
		afterRender(route);

		if (lastHash !== location.hash) {
			lastHash = location.hash;
			window.scrollTo(0, 0);
		}
	} catch (error) {
		if (token !== renderToken) return;
		view.innerHTML = emptyBlock('Something went wrong', errorText(error), `<button class="btn btn-primary" data-action="refresh">Try again</button>`, 'alert');
	}
}

/* ── Shared fragments ──────────────────────────────────────────────────── */

function bootMarkup() {
	return `<div class="boot"><div><div class="brand-mark">a</div><p>Opening the ledger console…</p></div></div>`;
}

function emptyBlock(title, copy, actions = '', iconName = 'wallet') {
	return `<div class="empty">
		<div class="empty-icon">${icon(iconName)}</div>
		<h3>${esc(title)}</h3>
		<p>${esc(copy)}</p>
		${actions}
	</div>`;
}

function statCard(iconName, value, label, note) {
	return `<div class="stat-card">
		<div class="stat-icon">${icon(iconName)}</div>
		<div class="stat-value">${value}</div>
		<div class="stat-label">${esc(label)}</div>
		<div class="stat-note">${esc(note)}</div>
	</div>`;
}

/* ── Overview ──────────────────────────────────────────────────────────── */

function offlineBanner() {
	if (state.health?.status === 'ok') return '';
	return `<section class="card tint" style="margin-bottom:18px">
		<div class="result-head">
			<div class="result-icon warn">${icon('alert')}</div>
			<div>
				<h2>API not reachable</h2>
				<p>The console is showing its last known state. Start the Spring Boot app, then press refresh.</p>
			</div>
		</div>
	</section>`;
}

function onboardingMarkup() {
	return `<section class="onboarding">
		<div class="onboarding-icon">${icon('bank')}</div>
		<div class="onboarding-copy">
			<h2>Your ledger is empty</h2>
			<p>Create two customers, fund their accounts, then move money between them. Every step posts a real double-entry journal entry — nothing is mocked.</p>
		</div>
		<div class="onboarding-actions">
			<button class="btn btn-primary" data-action="seed">${icon('sparkles')} Seed demo ledger</button>
			<button class="btn btn-tint" data-action="new-customer">Create a customer</button>
		</div>
	</section>`;
}

function recentMarkup(entries) {
	const body = entries.length
		? `<div class="table-wrap"><table class="table">
			<thead><tr><th style="width:38px"></th><th>Entry</th><th>Type</th><th class="num">Amount</th><th class="num hide-sm">When</th></tr></thead>
			<tbody>${entries.map((entry) => `<tr class="clickable" tabindex="0" data-action="open-entry" data-id="${esc(entry.id)}">
				<td><span class="kind-dot ${entry.kind.toLowerCase()}">${icon(kindIcon(entry.kind))}</span></td>
				<td>
					<span class="cell-title">${esc(entry.description || kindLabel(entry.kind))}</span>
					<span class="cell-sub mono">${esc(entry.reference)}</span>
				</td>
				<td><span class="pill neutral">${esc(kindLabel(entry.kind))}</span></td>
				<td class="num">${money(entryAmount(entry))}</td>
				<td class="num cell-sub hide-sm">${formatDate(entry.postedAt, true)}</td>
			</tr>`).join('')}</tbody>
		</table></div>`
		: `<p class="hint" style="padding:18px 0">No journal entries yet. Seed the demo ledger to see the books move.</p>`;

	return `<div class="card-head">
		<div><h2 class="card-title">Recent activity</h2><p class="card-sub">Every row is a balanced journal entry.</p></div>
		<a class="card-link" href="#/ledger">Open ledger ${icon('arrow-right')}</a>
	</div>${body}`;
}

function accountsPreviewMarkup(accounts) {
	const body = accounts.length
		? accounts.map((account) => `<a class="account-line" href="#/accounts/${esc(account.id)}">
			<span class="avatar">${esc(initials(customerName(account.customerId)))}</span>
			<span class="account-line-main">
				<span class="account-line-name">${esc(customerName(account.customerId))}</span>
				<span class="mono cell-sub">${esc(account.accountNumber)}</span>
			</span>
			<span class="account-line-amt">${money(account.balance, account.currency)}</span>
		</a>`).join('')
		: `<p class="hint" style="padding:10px 0">No accounts yet.</p>`;

	return `<div class="card-head">
		<div><h2 class="card-title">Accounts</h2><p class="card-sub">Balances derived from journal lines.</p></div>
		<a class="card-link" href="#/accounts">All ${icon('arrow-right')}</a>
	</div>${body}`;
}

function shortcutsMarkup() {
	return `<p class="eyebrow">Shortcuts</p>
		<h2 class="card-title" style="margin-top:6px">Move the books forward</h2>
		<div class="quick-actions">
			<button class="btn btn-tint btn-sm" data-action="new-customer">${icon('plus')} Customer</button>
			<button class="btn btn-tint btn-sm" data-action="open-account">${icon('wallet')} Account</button>
			<a class="btn btn-tint btn-sm" href="#/transfer">${icon('transfer')} Transfer</a>
		</div>`;
}

function viewOverview() {
	const accounts = state.accounts;
	const total = accounts.reduce((sum, account) => sum + Number(account.balance || 0), 0);
	const active = accounts.filter((account) => account.status === 'ACTIVE').length;
	const trial = state.trial;
	const balanced = Boolean(trial?.balanced);
	const topAccounts = [...accounts]
		.sort((left, right) => Number(right.balance || 0) - Number(left.balance || 0))
		.slice(0, 5);

	return `${offlineBanner()}
	<section class="hero">
		<div class="hero-main">
			<p class="eyebrow on-dark">Total customer deposits</p>
			<div class="hero-amount">${money(total)}</div>
			<p class="hero-sub">${plural(active, 'active account')} · ${plural(state.customers.length, 'customer')} · INR</p>
			<div class="hero-actions">
				<a class="btn btn-primary" href="#/transfer">${icon('transfer')} Move money</a>
				<button class="btn btn-glass" data-action="open-account">${icon('plus')} Open account</button>
			</div>
		</div>
		<div class="hero-side">
			<div class="hero-side-head">
				<span class="eyebrow on-dark">Ledger integrity</span>
				${balanced
					? `<span class="pill ok-dark">${icon('check')} Balanced</span>`
					: `<span class="pill warn">${icon('alert')} Check</span>`}
			</div>
			<div class="kv"><span>Total debits</span><strong>${money(trial?.totalDebit ?? 0)}</strong></div>
			<div class="kv"><span>Total credits</span><strong>${money(trial?.totalCredit ?? 0)}</strong></div>
			<div class="kv"><span>Difference</span><strong class="${balanced ? 'difference-zero' : 'out'}">${money(trial?.difference ?? 0)}</strong></div>
			<a class="hero-link" href="#/reports">View trial balance ${icon('arrow-right')}</a>
		</div>
	</section>

	${accounts.length ? '' : onboardingMarkup()}

	<section class="stat-grid">
		${statCard('wallet', accounts.length, 'Accounts', 'Ledger-backed deposit accounts')}
		${statCard('users', state.customers.length, 'Customers', 'Records ready for KYC')}
		${statCard('book', state.journal.length, 'Journal entries', 'Double-entry postings')}
		${statCard('layers', state.gl.length, 'GL accounts', 'Chart of accounts')}
	</section>

	<div class="grid-2">
		<section class="card">${recentMarkup(state.journal.slice(0, 6))}</section>
		<div class="stack">
			<section class="card">${accountsPreviewMarkup(topAccounts)}</section>
			<section class="card tint">${shortcutsMarkup()}</section>
		</div>
	</div>`;
}

/* ── Accounts ──────────────────────────────────────────────────────────── */

function filterAccounts(query) {
	const needle = query.trim().toLowerCase();
	if (!needle) return state.accounts;
	return state.accounts.filter((account) => {
		const haystack = [
			account.accountNumber,
			customerName(account.customerId),
			account.type,
			account.status,
			account.currency
		].join(' ').toLowerCase();
		return haystack.includes(needle);
	});
}

function accountRows(accounts) {
	if (!accounts.length) {
		return `<tr><td class="table-empty" colspan="6">No accounts match that search.</td></tr>`;
	}
	return accounts.map((account) => `<tr class="clickable" tabindex="0" data-action="account" data-id="${esc(account.id)}">
		<td>
			<div class="account-cell">
				<span class="avatar">${esc(initials(customerName(account.customerId)))}</span>
				<span><span class="cell-title">${esc(customerName(account.customerId))}</span><span class="cell-sub mono">${esc(account.accountNumber)}</span></span>
			</div>
		</td>
		<td><span class="pill neutral">${esc(account.type)}</span></td>
		<td>${statusPill(account.status)}</td>
		<td class="num"><strong>${money(account.balance, account.currency)}</strong></td>
		<td class="hide-sm cell-sub">${formatDate(account.openedAt)}</td>
		<td class="chev">${icon('chevron')}</td>
	</tr>`).join('');
}

function viewAccounts() {
	const list = filterAccounts(state.accountQuery);
	const body = state.accounts.length
		? `<div class="table-wrap"><table class="table">
			<thead><tr><th>Account</th><th>Type</th><th>Status</th><th class="num">Balance</th><th class="hide-sm">Opened</th><th></th></tr></thead>
			<tbody id="accounts-body">${accountRows(list)}</tbody>
		</table></div>`
		: emptyBlock('No accounts yet', 'Open an account to create a ledger-backed deposit balance for a customer.',
			`<button class="btn btn-primary" data-action="open-account">${icon('plus')} Open account</button>`, 'wallet');

	return `<div class="toolbar">
		<div class="search">${icon('search')}<input class="input" id="account-search" type="search" placeholder="Search number, customer, type…" value="${esc(state.accountQuery)}" autocomplete="off"></div>
		<div class="toolbar-meta">
			<span id="accounts-count">${list.length} of ${state.accounts.length}</span>
			<button class="btn btn-primary" data-action="open-account">${icon('plus')} Open account</button>
		</div>
	</div>
	<section class="card">${body}</section>`;
}

function bindAccountSearch() {
	const input = $('#account-search');
	if (!input) return;
	input.addEventListener('input', () => {
		state.accountQuery = input.value;
		const list = filterAccounts(input.value);
		const body = $('#accounts-body');
		if (body) body.innerHTML = accountRows(list);
		const count = $('#accounts-count');
		if (count) count.textContent = `${list.length} of ${state.accounts.length}`;
	});
}

/* ── Account detail ────────────────────────────────────────────────────── */

function holdsMarkup(account) {
	const holds = state.holdsId === account.id ? state.holds : [];
	const rows = holds.length
		? holds.map((hold) => `<tr>
			<td><span class="cell-title">${esc(hold.reason)}</span><span class="cell-sub mono">${esc(String(hold.id).slice(0, 8))} · ${formatDate(hold.createdAt, true)}</span></td>
			<td class="num"><strong>${money(hold.amount, account.currency)}</strong></td>
			<td><span class="pill ${hold.status === 'ACTIVE' ? 'warn' : 'ok'}">${esc(hold.status)}</span></td>
			<td class="num">${hold.status === 'ACTIVE' && account.status !== 'CLOSED'
				? `<button class="btn btn-tint btn-sm" data-action="release-hold" data-id="${esc(hold.id)}" data-account="${esc(account.id)}">${icon('check')} Release</button>`
				: hold.releasedAt ? `<span class="cell-sub">${formatDate(hold.releasedAt, true)}</span>` : ''}</td>
		</tr>`).join('')
		: `<tr><td class="table-empty" colspan="4">No holds placed on this account.</td></tr>`;

	return `<section class="card">
		<div class="card-head">
			<div><h2 class="card-title">Holds</h2><p class="card-sub">Reserved funds lower available balance without posting a journal entry.</p></div>
			${account.status === 'ACTIVE' ? `<button class="btn btn-primary btn-sm" data-action="place-hold" data-id="${esc(account.id)}">${icon('lock')} Place hold</button>` : ''}
		</div>
		<div class="table-wrap"><table class="table">
			<thead><tr><th>Reason</th><th class="num">Amount</th><th>Status</th><th class="num">Action</th></tr></thead>
			<tbody>${rows}</tbody>
		</table></div>
	</section>`;
}

function statusControlsMarkup(account) {
	const status = account.status;
	let note;
	let actions = '';
	if (status === 'ACTIVE') {
		note = 'Active accounts can post all movements and receive holds.';
		actions = `<button class="btn btn-tint" data-action="freeze-account" data-id="${esc(account.id)}">${icon('lock')} Freeze</button>
			<button class="btn btn-tint" data-action="dormant-account" data-id="${esc(account.id)}">${icon('moon')} Mark dormant</button>
			<button class="btn btn-ghost" data-action="close-account" data-id="${esc(account.id)}">${icon('x')} Close</button>`;
	} else if (status === 'FROZEN') {
		note = 'Frozen accounts reject deposits, withdrawals, transfers, adjustments, holds and reversals.';
		actions = `<button class="btn btn-primary" data-action="unfreeze-account" data-id="${esc(account.id)}">${icon('shield')} Unfreeze</button>
			<button class="btn btn-ghost" data-action="close-account" data-id="${esc(account.id)}">${icon('x')} Close</button>`;
	} else if (status === 'DORMANT') {
		note = 'Dormant accounts reject movements until reactivated.';
		actions = `<button class="btn btn-primary" data-action="reactivate-account" data-id="${esc(account.id)}">${icon('sun')} Reactivate</button>
			<button class="btn btn-ghost" data-action="close-account" data-id="${esc(account.id)}">${icon('x')} Close</button>`;
	} else {
		note = 'Closed accounts are terminal. No further movements, holds or reversals can post.';
	}
	return `<section class="card">
		<div class="card-head">
			<div><h2 class="card-title">Account status</h2><p class="card-sub">Lifecycle changes require a reason and are written to the audit trail.</p></div>
			${statusPill(status)}
		</div>
		<p class="form-note">${icon('shield')} ${esc(note)}</p>
		<div class="status-actions">${actions || `<span class="cell-sub">No further status changes available.</span>`}</div>
	</section>`;
}

function feesMarkup(account) {
	const isSavings = account.type === 'SAVINGS';
	const rate = Number(account.interestRate || 0);
	const active = account.status === 'ACTIVE';
	const rateText = `${rate.toFixed(4)}% p.a.`;
	return `<section class="card">
		<div class="card-head">
			<div><h2 class="card-title">Fees &amp; interest</h2><p class="card-sub">Fees credit <span class="mono">4000</span> Fee Income; accruals debit <span class="mono">5000</span> Interest Expense.</p></div>
			<span class="pill ${isSavings && rate > 0 ? 'ok' : 'neutral'}">${isSavings ? rateText : 'No interest'}</span>
		</div>
		<div class="kv"><span>Annual rate</span><strong>${isSavings ? rateText : 'Savings accounts only'}</strong></div>
		<p class="form-note">${icon('book')} Daily accrual runs for ACTIVE savings accounts with a positive rate: balance x rate / 36500, rounded to 2 decimals and posted at most once per UTC date.</p>
		<div class="status-actions">
			${active ? `<button class="btn btn-tint" data-action="charge-fee" data-id="${esc(account.id)}">${icon('chart')} Charge fee</button>` : ''}
			${isSavings ? `<button class="btn btn-tint" data-action="set-interest-rate" data-id="${esc(account.id)}">${icon('sliders')} Set interest rate</button>` : ''}
			${!active && !isSavings ? `<span class="cell-sub">No fee or interest actions while the account is ${esc(account.status)}.</span>` : ''}
		</div>
	</section>`;
}

async function viewAccount(id, token) {
	if (!id) return emptyBlock('Account not found', 'That account id is not valid.', `<a class="btn btn-primary" href="#/accounts">All accounts</a>`, 'alert');

	let account = accountById(id);
	let statement = state.statementId === id ? state.statement : null;
	let holds = state.holdsId === id ? state.holds : null;

	try {
		if (!account) account = (await api(`/accounts/${id}`)).data;
		if (!statement) statement = (await api(`/accounts/${id}/statement`)).data;
		if (!holds) holds = (await api(`/accounts/${id}/holds`)).data;
	} catch (error) {
		if (error.status === 404) {
			return emptyBlock('Account not found', 'It may have been removed, or the id is wrong.', `<a class="btn btn-primary" href="#/accounts">All accounts</a>`, 'alert');
		}
		throw error;
	}

	if (token !== renderToken) return '';

	state.statement = statement;
	state.statementId = id;
	state.holds = holds || [];
	state.holdsId = id;

	const title = $('#page-title');
	if (title) title.textContent = `Account ${account.accountNumber}`;

	const entries = [...(statement?.entries || [])].reverse();
	const rows = entries.length
		? entries.map((entry) => `<tr>
			<td class="hide-sm cell-sub">${formatDate(entry.postedAt, true)}</td>
			<td>
				<span class="cell-title">${esc(entry.description || kindLabel(entry.kind))}</span>
				<span class="cell-sub mono">${esc(entry.reference)}</span>
			</td>
			<td><span class="pill neutral">${esc(kindLabel(entry.kind))}</span></td>
			<td class="num out">${Number(entry.debit) ? money(entry.debit) : '—'}</td>
			<td class="num in">${Number(entry.credit) ? money(entry.credit) : '—'}</td>
			<td class="num"><strong>${money(entry.balance)}</strong></td>
		</tr>`).join('')
		: `<tr><td class="table-empty" colspan="6">No postings yet. Deposit money to start the statement.</td></tr>`;

	const active = account.status === 'ACTIVE';
	const heroActions = active
		? `<button class="btn btn-primary" data-action="deposit" data-id="${esc(account.id)}">${icon('deposit')} Deposit</button>
			<button class="btn btn-glass" data-action="withdraw" data-id="${esc(account.id)}">${icon('withdraw')} Withdraw</button>
			<button class="btn btn-glass" data-action="adjust" data-id="${esc(account.id)}">${icon('sliders')} Adjust</button>
			<a class="btn btn-glass" href="#/transfer">${icon('transfer')} Transfer</a>`
		: `<span class="pill warn">${icon('lock')} ${esc(account.status)} · money actions paused</span>`;

	return `<a class="back-link" href="#/accounts">${icon('arrow-left')} All accounts</a>
	<section class="hero account-hero">
		<div class="hero-main">
			<span class="account-chip">${esc(account.type)} · ${esc(account.currency)}</span>
			<div class="hero-amount">${money(account.balance, account.currency)}</div>
			<p class="hero-sub">${esc(customerName(account.customerId))} · <span class="mono">${esc(account.accountNumber)}</span></p>
			<div class="hero-actions">${heroActions}</div>
		</div>
		<div class="hero-side">
			<div class="kv"><span>Status</span>${statusPill(account.status)}</div>
			<div class="kv"><span>Available</span><strong>${money(account.availableBalance ?? account.balance, account.currency)}</strong></div>
			<div class="kv"><span>Held</span><strong>${money(account.heldAmount ?? 0, account.currency)}</strong></div>
			${account.type === 'SAVINGS' ? `<div class="kv"><span>Interest rate</span><strong>${Number(account.interestRate || 0).toFixed(4)}% p.a.</strong></div>` : ''}
			<div class="kv"><span>Opened</span><strong>${formatDate(account.openedAt)}</strong></div>
			<div class="kv"><span>GL code</span><span class="mono">${esc(account.accountNumber)}</span></div>
			<div class="kv"><span>Account ID</span><span class="mono copyable" data-action="copy" data-copy="${esc(account.id)}" title="Copy account id">${esc(account.id.slice(0, 8))}…</span></div>
		</div>
	</section>

	<section class="card">
		<div class="card-head">
			<div><h2 class="card-title">Statement</h2><p class="card-sub">${plural(entries.length, 'ledger line')} · newest first</p></div>
			${statusPill(account.status)}
		</div>
		<div class="table-wrap"><table class="table">
			<thead><tr><th class="hide-sm">Date</th><th>Entry</th><th>Type</th><th class="num">Debit</th><th class="num">Credit</th><th class="num">Balance</th></tr></thead>
			<tbody>${rows}</tbody>
		</table></div>
	</section>

	<div class="grid-2">
		${holdsMarkup(account)}
		${feesMarkup(account)}
	</div>
	<div style="margin-top:18px">${statusControlsMarkup(account)}</div>`;
}

/* ── Transfer ──────────────────────────────────────────────────────────── */

const activeAccounts = () => state.accounts.filter((account) => account.status === 'ACTIVE');

function accountOptions(selectedId, accounts = activeAccounts()) {
	return accounts.map((account) => `<option value="${esc(account.id)}" ${account.id === selectedId ? 'selected' : ''}>${esc(account.accountNumber)} · ${esc(customerName(account.customerId))} — ${money(account.availableBalance ?? account.balance, account.currency)}</option>`).join('');
}

function transferResultMarkup() {
	const last = state.lastTransfer;
	if (!last) return '';
	const result = last.result;
	const replayed = Boolean(result.replayed) || last.status === 200;

	return `<section class="card result-card">
		<div class="result-head">
			<div class="result-icon">${icon('check')}</div>
			<div>
				<h2>${replayed ? 'Replay detected — no double spend' : 'Transfer posted'}</h2>
				<p>${replayed ? 'The same idempotency key returned the original entry.' : `Journal entry ${esc(result.reference)} is balanced and posted.`}</p>
			</div>
			<span class="pill ${replayed ? 'indigo' : 'ok'}">${replayed ? 'Replayed' : 'Posted'}</span>
		</div>
		<div class="result-grid">
			<div><span class="label">Reference</span><strong class="mono">${esc(result.reference)}</strong></div>
			<div><span class="label">Amount</span><strong>${money(result.amount, result.currency)}</strong></div>
			<div><span class="label">From balance</span><strong>${money(result.fromBalance, result.currency)}</strong></div>
			<div><span class="label">To balance</span><strong>${money(result.toBalance, result.currency)}</strong></div>
		</div>
		<div class="result-actions">
			<button class="btn btn-tint" data-action="replay">${icon('refresh')} Replay same key</button>
			<button class="btn btn-ghost" data-action="reset-transfer">New transfer</button>
			<button class="btn btn-ghost" data-action="copy" data-copy="${esc(last.key)}">${icon('copy')} Copy key</button>
		</div>
	</section>`;
}

function viewTransfer() {
	if (state.accounts.length < 2) {
		return emptyBlock(
			'Two accounts needed',
			'A transfer needs a source and a destination. Seed the demo ledger or open another account first.',
			`<button class="btn btn-primary" data-action="seed">${icon('sparkles')} Seed demo ledger</button>
			 <button class="btn btn-tint" data-action="open-account">${icon('plus')} Open account</button>`,
			'transfer'
		);
	}

	const first = state.accounts[0];
	const second = state.accounts[1];
	const key = crypto.randomUUID();

	return `<div class="grid-2">
		<section class="card">
			<div class="card-head">
				<div>
					<p class="eyebrow">New transfer</p>
					<h2 class="card-title" style="margin-top:6px">Move money between accounts</h2>
					<p class="card-sub">Posts one journal entry with two balanced lines.</p>
				</div>
			</div>
			<form id="form-transfer" class="form" novalidate>
				<div class="field-row">
					<div class="field">
						<label class="label" for="tr-from">From account</label>
						<select class="input" id="tr-from" name="fromAccountId">${accountOptions(first.id)}</select>
					</div>
					<div class="field">
						<label class="label" for="tr-to">To account</label>
						<select class="input" id="tr-to" name="toAccountId">${accountOptions(second.id)}</select>
					</div>
				</div>
				<div class="field-row">
					<div class="field">
						<label class="label" for="tr-amount">Amount</label>
						<div class="input-prefix"><span class="prefix">₹</span><input class="input" id="tr-amount" name="amount" type="number" min="0.01" step="0.01" inputmode="decimal" placeholder="0.00" required></div>
					</div>
					<div class="field">
						<label class="label" for="tr-description">Description</label>
						<input class="input" id="tr-description" name="description" maxlength="200" placeholder="Monthly savings">
					</div>
				</div>
				<div class="field">
					<label class="label" for="tr-key">Idempotency key</label>
					<div class="input-row">
						<input class="input mono" id="tr-key" name="key" value="${key}" readonly>
						<button type="button" class="btn btn-tint btn-sm" data-action="new-key">${icon('refresh')} New key</button>
					</div>
					<p class="hint">Reusing this key with the same payload returns the original posting — no double spend.</p>
				</div>
				<p class="form-error" id="tr-error" hidden></p>
				<div class="form-actions">
					<button class="btn btn-primary" type="submit" id="tr-submit">${icon('transfer')} Send transfer</button>
					<span class="hint">Both balances update atomically.</span>
				</div>
			</form>
		</section>
		<aside class="stack">
			<section class="card night">
				<p class="eyebrow on-dark">Why it is safe</p>
				<h2 class="card-title" style="margin-top:6px">Built for retries</h2>
				<div class="safety-list">
					<div class="safety-item">
						<span class="icon-wrap">${icon('lock')}</span>
						<div><strong>Deterministic row locks</strong><span>Both accounts are locked in UUID order before funds are checked.</span></div>
					</div>
					<div class="safety-item">
						<span class="icon-wrap">${icon('shield')}</span>
						<div><strong>Idempotent by key</strong><span>A retry returns the original entry instead of moving money twice.</span></div>
					</div>
					<div class="safety-item">
						<span class="icon-wrap">${icon('book')}</span>
						<div><strong>Double-entry always</strong><span>One debit and one credit post inside the same transaction.</span></div>
					</div>
				</div>
				<div class="code">SELECT ... FOR UPDATE
Idempotency-Key: ${key.slice(0, 8)}…</div>
			</section>
			<section class="card tint">
				<p class="eyebrow">Source available</p>
				<p class="hero-amount sm" id="tr-available">${money(first.balance, first.currency)}</p>
				<div class="quick-amounts">
					${[100, 500, 1000, 5000].map((amount) => `<button type="button" class="btn btn-tint btn-sm" data-action="quick-amount" data-amount="${amount}">${money(amount, 'INR', 0)}</button>`).join('')}
				</div>
				<a class="card-link" href="#/accounts" style="margin-top:16px">View accounts ${icon('arrow-right')}</a>
			</section>
		</aside>
	</div>
	${transferResultMarkup()}`;
}

function bindTransfer() {
	const form = $('#form-transfer');
	if (!form) return;

	const from = $('#tr-from');
	const refreshAvailable = () => {
		const account = accountById(from.value);
		const available = $('#tr-available');
		if (account && available) available.textContent = money(account.balance, account.currency);
	};
	from.addEventListener('change', refreshAvailable);
	refreshAvailable();

	form.addEventListener('submit', async (event) => {
		event.preventDefault();
		const errorElement = $('#tr-error');
		const submit = $('#tr-submit');
		const data = new FormData(form);
		const payload = {
			fromAccountId: String(data.get('fromAccountId') || ''),
			toAccountId: String(data.get('toAccountId') || ''),
			amount: Number(data.get('amount')),
			description: String(data.get('description') || '').trim() || null
		};
		const key = String(data.get('key') || '').trim() || crypto.randomUUID();

		try {
			errorElement.hidden = true;
			if (payload.fromAccountId === payload.toAccountId) throw new Error('Choose two different accounts.');
			if (!Number.isFinite(payload.amount) || payload.amount <= 0) throw new Error('Enter an amount greater than zero.');

			submit.disabled = true;
			submit.innerHTML = `<span class="spinner"></span> Posting…`;

			const { data: result, status } = await api('/transfers', {
				method: 'POST',
				body: payload,
				headers: { 'Idempotency-Key': key }
			});

			state.lastTransfer = { payload, key, result, status };
			state.statementId = null;
			await refresh({ quiet: true });
			toast(status === 200 ? 'Replay confirmed — the original posting was returned.' : `Transfer ${result.reference} posted.`);
		} catch (error) {
			errorElement.textContent = errorWithCode(error);
			errorElement.hidden = false;
			submit.disabled = false;
			submit.innerHTML = `${icon('transfer')} Send transfer`;
		}
	});
}

/* ── Customers ─────────────────────────────────────────────────────────── */

function customerAccounts(customerId) {
	return state.accounts.filter((account) => account.customerId === customerId);
}

function viewCustomers() {
	const rows = state.customers.map((customer) => {
		const accounts = customerAccounts(customer.id);
		const chips = accounts.length
			? `<div class="chip-row">${accounts.map((account) => `<a class="mini-chip" href="#/accounts/${esc(account.id)}">${esc(account.accountNumber.slice(-4))} · ${money(account.balance, account.currency)}</a>`).join('')}</div>`
			: `<span class="cell-sub">No accounts</span>`;

		return `<tr>
			<td>
				<div class="account-cell">
					<span class="avatar indigo">${esc(initials(`${customer.firstName} ${customer.lastName}`))}</span>
					<span><span class="cell-title">${esc(customer.firstName)} ${esc(customer.lastName)}</span><span class="cell-sub">${esc(customer.email)}</span></span>
				</div>
			</td>
			<td>${chips}</td>
			<td class="hide-sm cell-sub">${formatDate(customer.createdAt)}</td>
			<td class="num"><button class="btn btn-tint btn-sm" data-action="open-account" data-customer="${esc(customer.id)}">${icon('plus')} Account</button></td>
		</tr>`;
	}).join('');

	const body = state.customers.length
		? `<div class="table-wrap"><table class="table">
			<thead><tr><th>Customer</th><th>Accounts</th><th class="hide-sm">Added</th><th></th></tr></thead>
			<tbody>${rows}</tbody>
		</table></div>`
		: emptyBlock('No customers yet', 'A customer record is the identity behind every account and posting.',
			`<button class="btn btn-primary" data-action="new-customer">${icon('plus')} New customer</button>`, 'users');

	return `<div class="toolbar">
		<div class="toolbar-meta"><span>${plural(state.customers.length, 'customer')} · ${plural(state.accounts.length, 'account')}</span></div>
		<button class="btn btn-primary" data-action="new-customer">${icon('plus')} New customer</button>
	</div>
	<section class="card">${body}</section>`;
}

/* ── General ledger ────────────────────────────────────────────────────── */

function journalMarkup() {
	if (!state.journal.length) {
		return emptyBlock('No journal entries', 'Deposits, withdrawals, transfers, reversals and adjustments all appear here as balanced postings.',
			`<button class="btn btn-primary" data-action="seed">${icon('sparkles')} Seed demo ledger</button>`, 'book');
	}

	return state.journal.map((entry) => {
		const canReverse = entry.kind !== 'REVERSAL' && !entry.reversedByEntryId;
		const flags = [];
		if (entry.reasonCode) {
			flags.push(`<span class="pill neutral">Reason: ${esc(reasonLabel(entry.reasonCode))}</span>`);
		}
		if (entry.reversedByEntryId) {
			const reversedBy = entry.reversedByReference || String(entry.reversedByEntryId).slice(0, 8);
			flags.push(`<span class="pill ok">Reversed by ${esc(reversedBy)}</span>`);
		}
		if (entry.reversalOfEntryId) {
			const original = state.journal.find((item) => item.id === entry.reversalOfEntryId);
			const target = original ? original.reference : String(entry.reversalOfEntryId).slice(0, 8);
			flags.push(`<span class="pill warn">Reverses ${esc(target)}</span>`);
		}
		const meta = flags.length || canReverse
			? `<div class="journal-meta">
				<div class="journal-tags">${flags.join('')}</div>
				${canReverse ? `<button type="button" class="btn btn-tint btn-sm" data-action="reverse-entry" data-id="${esc(entry.id)}">${icon('undo')} Reverse / void</button>` : ''}
			</div>`
			: '';

		return `<details class="journal-entry" ${state.openEntry === entry.id ? 'open' : ''}>
		<summary>
			<span class="kind-dot ${entry.kind.toLowerCase()}">${icon(kindIcon(entry.kind))}</span>
			<span class="je-main"><strong>${esc(entry.description || kindLabel(entry.kind))}</strong><span>${esc(entry.reference)}</span></span>
			<span class="pill neutral">${esc(kindLabel(entry.kind))}</span>
			<span class="num je-amount">${money(entryAmount(entry))}</span>
			<span class="je-when">${formatDate(entry.postedAt, true)}</span>
			<span class="chev">${icon('chevron')}</span>
		</summary>
		<div class="journal-lines">
			${meta}
			<table class="table">
				<thead><tr><th>GL account</th><th>Direction</th><th class="num">Amount</th></tr></thead>
				<tbody>${(entry.lines || []).map((line) => `<tr>
					<td><span class="endpoint-path">${esc(line.glCode)}</span> <span class="cell-sub">${esc(glName(line.glCode))}</span></td>
					<td><span class="pill ${line.direction === 'CREDIT' ? 'ok' : 'neutral'}">${esc(line.direction)}</span></td>
					<td class="num ${line.direction === 'CREDIT' ? 'in' : 'out'}">${money(line.amount)}</td>
				</tr>`).join('')}</tbody>
			</table>
		</div>
	</details>`;
	}).join('');
}

function chartMarkup() {
	if (!state.gl.length) {
		return emptyBlock('No chart of accounts', 'The chart is seeded by Flyway migration V2.', '', 'layers');
	}
	return `<div class="table-wrap"><table class="table">
		<thead><tr><th>Code</th><th>Name</th><th>Type</th><th>Normal</th><th>System</th></tr></thead>
		<tbody>${state.gl.map((account) => `<tr>
			<td><span class="mono">${esc(account.code)}</span></td>
			<td><span class="cell-title">${esc(account.name)}</span>${account.parentCode ? `<span class="cell-sub">Parent ${esc(account.parentCode)}</span>` : ''}</td>
			<td><span class="pill neutral">${esc(account.type)}</span></td>
			<td class="cell-sub">${esc(account.normalBalance)}</td>
			<td>${account.systemAccount ? `<span class="pill indigo">Control</span>` : `<span class="cell-sub">—</span>`}</td>
		</tr>`).join('')}</tbody>
	</table></div>`;
}

function viewLedger() {
	const journal = state.ledgerTab !== 'chart';
	return `<div class="toolbar">
		<div class="tabs" role="tablist">
			<button class="tab ${journal ? 'is-active' : ''}" data-action="ledger-tab" data-tab="journal" role="tab" aria-selected="${journal}">Journal</button>
			<button class="tab ${journal ? '' : 'is-active'}" data-action="ledger-tab" data-tab="chart" role="tab" aria-selected="${!journal}">Chart of accounts</button>
		</div>
		<div class="toolbar-meta">
			<span>${journal ? plural(state.journal.length, 'entry', 'entries') : plural(state.gl.length, 'account')}</span>
			<a class="card-link" href="#/reports">Trial balance ${icon('arrow-right')}</a>
		</div>
	</div>
	<section class="card">${journal ? journalMarkup() : chartMarkup()}</section>`;
}

/* ── Trial balance ─────────────────────────────────────────────────────── */

function accrualMarkup() {
	const rows = state.accruals.length
		? state.accruals.map((row) => `<tr>
			<td class="mono">${esc(row.accrualDate)}</td>
			<td><span class="cell-title mono">${esc(row.accountNumber)}</span><span class="cell-sub mono">${esc(row.entryReference)}</span></td>
			<td class="num hide-sm">${Number(row.annualRate || 0).toFixed(4)}%</td>
			<td class="num hide-sm">${money(row.balanceBasis)}</td>
			<td class="num"><strong>${money(row.amount)}</strong></td>
		</tr>`).join('')
		: `<tr><td class="table-empty" colspan="5">No interest accruals yet. Set a savings rate, then run accrual.</td></tr>`;
	return `<section class="card" style="margin-top:18px">
		<div class="card-head">
			<div><h2 class="card-title">Interest accruals</h2><p class="card-sub">Daily accrual posts <span class="mono">DEBIT 5000 / CREDIT customer account</span>, once per account and UTC date. The scheduler runs at 00:05 UTC.</p></div>
			<button class="btn btn-primary btn-sm" data-action="run-accrual">${icon('clock')} Run accrual</button>
		</div>
		<div class="table-wrap"><table class="table">
			<thead><tr><th>Date</th><th>Account / entry</th><th class="num hide-sm">Rate</th><th class="num hide-sm">Balance basis</th><th class="num">Interest</th></tr></thead>
			<tbody>${rows}</tbody>
		</table></div>
	</section>`;
}

function viewReports() {
	const trial = state.trial;
	if (!trial) {
		return emptyBlock('Trial balance unavailable', 'The report is derived from the journal. Check that the API is running.',
			`<button class="btn btn-primary" data-action="refresh">Refresh</button>`, 'chart');
	}

	const rows = trial.accounts.length
		? trial.accounts.map((row) => `<tr>
			<td><span class="mono">${esc(row.code)}</span></td>
			<td><span class="cell-title">${esc(row.name)}</span></td>
			<td><span class="pill neutral">${esc(row.type)}</span></td>
			<td class="hide-sm cell-sub">${esc(row.normalBalance)}</td>
			<td class="num">${money(row.debit)}</td>
			<td class="num">${money(row.credit)}</td>
			<td class="num"><strong>${money(row.balance)}</strong></td>
		</tr>`).join('')
		: `<tr><td class="table-empty" colspan="7">No accounts in the ledger yet.</td></tr>`;

	return `<section class="hero">
		<div class="hero-main">
			<p class="eyebrow on-dark">Trial balance</p>
			<div class="hero-amount">${money(trial.difference)}</div>
			<p class="hero-sub">Difference between total debits and total credits, as of ${formatDate(trial.asOf, true)}.</p>
			<div class="hero-actions">
				<span class="pill ${trial.balanced ? 'ok-dark' : 'warn'}">${icon(trial.balanced ? 'check' : 'alert')} ${trial.balanced ? 'Books balanced' : 'Out of balance'}</span>
				<button class="btn btn-glass" data-action="download-trial">${icon('download')} Download JSON</button>
			</div>
		</div>
		<div class="hero-side">
			<div class="kv"><span>Total debits</span><strong>${money(trial.totalDebit)}</strong></div>
			<div class="kv"><span>Total credits</span><strong>${money(trial.totalCredit)}</strong></div>
			<div class="kv"><span>Accounts</span><strong>${trial.accounts.length}</strong></div>
			<div class="kv"><span>Status</span><span class="pill ${trial.balanced ? 'ok-dark' : 'warn'}">${trial.balanced ? 'Balanced' : 'Review'}</span></div>
		</div>
	</section>

	<section class="card">
		<div class="card-head">
			<div><h2 class="card-title">Accounts</h2><p class="card-sub">Customer sub-accounts roll up under control account 2000.</p></div>
		</div>
		<div class="table-wrap"><table class="table">
			<thead><tr><th>Code</th><th>Name</th><th>Type</th><th class="hide-sm">Normal</th><th class="num">Debit</th><th class="num">Credit</th><th class="num">Balance</th></tr></thead>
			<tbody>${rows}</tbody>
			<tfoot><tr>
				<td colspan="4">Totals</td>
				<td class="num">${money(trial.totalDebit)}</td>
				<td class="num">${money(trial.totalCredit)}</td>
				<td class="num"><strong class="${trial.balanced ? 'difference-zero' : 'out'}">${money(trial.difference)}</strong></td>
			</tr></tfoot>
		</table></div>
	</section>
	${accrualMarkup()}`;
}

/* ── API & health ──────────────────────────────────────────────────────── */

const ENDPOINTS = [
	{ group: 'Health', method: 'GET', path: '/health', description: 'Liveness probe' },
	{ group: 'Auth', method: 'GET', path: '/auth/status', description: 'Check whether sign-in is required and who is signed in' },
	{ group: 'Auth', method: 'POST', path: '/auth/login', description: 'Sign in and set the HttpOnly session cookie' },
	{ group: 'Auth', method: 'POST', path: '/auth/logout', description: 'Revoke the session and clear the cookie' },
	{ group: 'Auth', method: 'POST', path: '/auth/change-password', description: 'Change your password and sign out every session' },
	{ group: 'Operators', method: 'GET', path: '/users', description: 'List operators (ADMIN)' },
	{ group: 'Operators', method: 'POST', path: '/users', description: 'Create an ADMIN, TELLER or AUDITOR (ADMIN)' },
	{ group: 'Audit', method: 'GET', path: '/audit-logs?limit=100', description: 'Recent audit rows (ADMIN or AUDITOR)' },
	{ group: 'Customers', method: 'GET', path: '/customers', description: 'List customers' },
	{ group: 'Customers', method: 'POST', path: '/customers', description: 'Create a customer' },
	{ group: 'Customers', method: 'GET', path: '/customers/{id}', description: 'Fetch one customer' },
	{ group: 'Accounts', method: 'GET', path: '/accounts', description: 'List every account with its balance' },
	{ group: 'Accounts', method: 'POST', path: '/accounts', description: 'Open an account and its GL sub-account' },
	{ group: 'Accounts', method: 'GET', path: '/accounts/{id}', description: 'Fetch one account' },
	{ group: 'Accounts', method: 'GET', path: '/accounts/{id}/statement', description: 'Chronological statement with available balance' },
	{ group: 'Accounts', method: 'POST', path: '/accounts/{id}/freeze', description: 'Freeze an ACTIVE account with a reason' },
	{ group: 'Accounts', method: 'POST', path: '/accounts/{id}/unfreeze', description: 'Unfreeze a FROZEN account with a reason' },
	{ group: 'Accounts', method: 'POST', path: '/accounts/{id}/dormant', description: 'Mark an ACTIVE account DORMANT with a reason' },
	{ group: 'Accounts', method: 'POST', path: '/accounts/{id}/reactivate', description: 'Reactivate a DORMANT account with a reason' },
	{ group: 'Accounts', method: 'POST', path: '/accounts/{id}/close', description: 'Close a zero-balance account with no active holds' },
	{ group: 'Accounts', method: 'PATCH', path: '/accounts/{id}/interest-rate', description: 'Set annual savings interest rate (0-100% p.a.)' },
	{ group: 'Holds', method: 'GET', path: '/accounts/{id}/holds', description: 'List holds on an account' },
	{ group: 'Holds', method: 'POST', path: '/accounts/{id}/holds', description: 'Reserve available balance without posting to the ledger' },
	{ group: 'Holds', method: 'POST', path: '/holds/{holdId}/release', description: 'Release an ACTIVE hold' },
	{ group: 'Money movement', method: 'POST', path: '/accounts/{id}/deposits', description: 'Post a deposit' },
	{ group: 'Money movement', method: 'POST', path: '/accounts/{id}/withdrawals', description: 'Post a withdrawal against available balance' },
	{ group: 'Money movement', method: 'POST', path: '/accounts/{id}/adjustments', description: 'Manual credit or debit adjustment with a reason code' },
	{ group: 'Money movement', method: 'POST', path: '/accounts/{id}/fees', description: 'Charge a fee against available balance (credits 4000)' },
	{ group: 'Money movement', method: 'POST', path: '/transfers', description: 'Transfer funds with an Idempotency-Key' },
	{ group: 'Books', method: 'GET', path: '/journal-entries?limit=50', description: 'Recent journal entries with lines and reversal links' },
	{ group: 'Books', method: 'GET', path: '/journal-entries/{id}', description: 'Fetch one journal entry with lines and reversal links' },
	{ group: 'Books', method: 'POST', path: '/journal-entries/{id}/reverse', description: 'Post an opposite REVERSAL entry with a reason code' },
	{ group: 'Books', method: 'GET', path: '/gl/accounts', description: 'Chart of accounts' },
	{ group: 'Books', method: 'GET', path: '/reports/trial-balance', description: 'Debit and credit totals' },
	{ group: 'Interest', method: 'GET', path: '/interest/accruals?limit=100', description: 'List daily interest accrual postings' },
	{ group: 'Interest', method: 'POST', path: '/interest/accruals', description: 'Run daily savings interest accrual for a UTC date' }
];

function viewApi() {
	const healthy = state.health?.status === 'ok';
	const groups = [...new Set(ENDPOINTS.map((endpoint) => endpoint.group))];

	return `<div class="grid-2">
		<section class="card ${healthy ? '' : 'tint'}">
			<div class="result-head">
				<div class="result-icon ${healthy ? '' : 'warn'}">${icon(healthy ? 'check' : 'alert')}</div>
				<div>
					<h2>${healthy ? 'API healthy' : 'API unreachable'}</h2>
					<p>${healthy ? 'The console is reading live data from the ledger.' : 'Start the Spring Boot server and refresh.'}</p>
				</div>
				<span class="pill ${healthy ? 'ok' : 'warn'}">${healthy ? 'Live' : 'Offline'}</span>
			</div>
			<div class="code">GET ${esc(location.origin)}/api/v1/health
${esc(JSON.stringify(state.health ?? { status: 'unreachable' }))}</div>
		</section>
		<section class="card tint">
			<p class="eyebrow">Base URL</p>
			<h2 class="card-title" style="margin-top:6px">Same origin, no CORS</h2>
			<p class="card-sub">Spring Boot serves this console at <span class="mono">/</span> and the API at <span class="mono">/api/v1</span>.</p>
			<div class="code light">${esc(location.origin)}/api/v1</div>
			<div class="form-actions">
				<a class="btn btn-tint btn-sm" href="/api/v1/health" target="_blank" rel="noreferrer">Open health JSON ${icon('arrow-right')}</a>
			</div>
		</section>
	</div>

	<section class="card" style="margin-top:18px">
		<div class="card-head">
			<div><h2 class="card-title">Endpoints</h2><p class="card-sub">RFC 9457 problem responses with stable machine-readable codes.</p></div>
		</div>
		${groups.map((group) => `<div class="api-group">
			<p class="api-group-title">${esc(group)}</p>
			<div class="table-wrap"><table class="table"><tbody>
				${ENDPOINTS.filter((endpoint) => endpoint.group === group).map((endpoint) => `<tr>
					<td style="width:62px"><span class="method ${endpoint.method.toLowerCase()}">${endpoint.method}</span></td>
					<td style="width:44%"><span class="endpoint-path">/api/v1${esc(endpoint.path)}</span></td>
					<td class="cell-sub">${esc(endpoint.description)}</td>
				</tr>`).join('')}
			</tbody></table></div>
		</div>`).join('')}
	</section>

	<section class="card night" style="margin-top:18px">
		<p class="eyebrow on-dark">Under the hood</p>
		<h2 class="card-title" style="margin-top:6px">The ledger is the source of truth</h2>
		<div class="safety-list">
			<div class="safety-item">
				<span class="icon-wrap">${icon('layers')}</span>
				<div><strong>No stored balances</strong><span>Every balance is SUM(credits) − SUM(debits) over journal lines, so it cannot drift.</span></div>
			</div>
			<div class="safety-item">
				<span class="icon-wrap">${icon('book')}</span>
				<div><strong>Balanced by construction</strong><span>Each posting writes equal debits and credits inside one transaction.</span></div>
			</div>
			<div class="safety-item">
				<span class="icon-wrap">${icon('lock')}</span>
				<div><strong>Safe retries</strong><span>Transfers claim the idempotency key, then lock accounts in UUID order before checking funds.</span></div>
			</div>
		</div>
	</section>`;
}

/* ── View registry & bindings ──────────────────────────────────────────── */

const VIEWS = {
	overview: viewOverview,
	accounts: viewAccounts,
	transfer: viewTransfer,
	customers: viewCustomers,
	ledger: viewLedger,
	reports: viewReports,
	api: viewApi
};

function afterRender(route) {
	if (route === 'accounts') bindAccountSearch();
	if (route === 'transfer') bindTransfer();
}

/* ── Actions ───────────────────────────────────────────────────────────── */

function onGlobalClick(event) {
	const target = event.target.closest?.('[data-action]');
	if (!target || target.disabled) return;
	const action = target.dataset.action;

	switch (action) {
		case 'refresh':
			refresh();
			break;
		case 'account':
			location.hash = `#/accounts/${target.dataset.id}`;
			break;
		case 'open-entry':
			state.openEntry = target.dataset.id;
			state.ledgerTab = 'journal';
			if (location.hash === '#/ledger') render();
			else location.hash = '#/ledger';
			break;
		case 'ledger-tab':
			state.ledgerTab = target.dataset.tab;
			render();
			break;
		case 'new-customer':
			openCustomerModal();
			break;
		case 'open-account':
			openAccountModal(target.dataset.customer);
			break;
		case 'deposit':
			openMoneyModal(target.dataset.id, 'deposit');
			break;
		case 'withdraw':
			openMoneyModal(target.dataset.id, 'withdrawal');
			break;
		case 'adjust':
			openAdjustmentModal(target.dataset.id);
			break;
		case 'reverse-entry':
			openReversalModal(target.dataset.id);
			break;
		case 'freeze-account':
			openStatusModal(target.dataset.id, 'freeze');
			break;
		case 'unfreeze-account':
			openStatusModal(target.dataset.id, 'unfreeze');
			break;
		case 'dormant-account':
			openStatusModal(target.dataset.id, 'dormant');
			break;
		case 'reactivate-account':
			openStatusModal(target.dataset.id, 'reactivate');
			break;
		case 'close-account':
			openStatusModal(target.dataset.id, 'close');
			break;
		case 'place-hold':
			openHoldModal(target.dataset.id);
			break;
		case 'release-hold':
			openReleaseHoldModal(target.dataset.id, target.dataset.account);
			break;
		case 'charge-fee':
			openFeeModal(target.dataset.id);
			break;
		case 'set-interest-rate':
			openInterestRateModal(target.dataset.id);
			break;
		case 'run-accrual':
			openAccrualModal();
			break;
		case 'seed':
			seedDemo();
			break;
		case 'new-key': {
			const key = $('#tr-key');
			if (key) key.value = crypto.randomUUID();
			break;
		}
		case 'quick-amount': {
			const amount = $('#tr-amount');
			if (amount) {
				amount.value = target.dataset.amount;
				amount.focus();
			}
			break;
		}
		case 'replay':
			replayTransfer();
			break;
		case 'reset-transfer':
			state.lastTransfer = null;
			render();
			break;
		case 'copy':
			copyText(target.dataset.copy || '');
			break;
		case 'download-trial':
			downloadTrialBalance();
			break;
		case 'close-modal':
			closeModal();
			break;
		default:
			break;
	}
}

function onKeydown(event) {
	if (event.key === 'Escape') {
		closeModal();
		return;
	}
	const row = event.target.closest?.('tr[data-action][tabindex]');
	if (row && (event.key === 'Enter' || event.key === ' ')) {
		event.preventDefault();
		row.click();
	}
}

/* ── Modal ─────────────────────────────────────────────────────────────── */

function openModal({ title, description = '', body, submitLabel = 'Save', submitIcon = 'check', onSubmit }) {
	const root = $('#modal-root');
	root.innerHTML = `<div class="modal-backdrop" data-modal-backdrop>
		<div class="modal" role="dialog" aria-modal="true" aria-labelledby="modal-title">
			<div class="modal-head">
				<div>
					<p class="eyebrow">Aastha</p>
					<h2 id="modal-title">${esc(title)}</h2>
					${description ? `<p>${esc(description)}</p>` : ''}
				</div>
				<button type="button" class="btn btn-ghost btn-icon" data-action="close-modal" aria-label="Close">${icon('x')}</button>
			</div>
			<form id="modal-form" novalidate>
				${body}
				<p class="form-error" id="modal-error" hidden></p>
				<div class="modal-actions">
					<button type="button" class="btn btn-ghost" data-action="close-modal">Cancel</button>
					<button type="submit" class="btn btn-primary" id="modal-submit">${icon(submitIcon)} <span>${esc(submitLabel)}</span></button>
				</div>
			</form>
		</div>
	</div>`;

	document.body.classList.add('modal-open');

	const form = $('#modal-form');
	const backdrop = $('[data-modal-backdrop]');
	backdrop.addEventListener('mousedown', (event) => {
		if (event.target === backdrop) closeModal();
	});

	form.addEventListener('submit', async (event) => {
		event.preventDefault();
		const button = $('#modal-submit');
		const errorElement = $('#modal-error');
		errorElement.hidden = true;
		button.disabled = true;
		const original = button.innerHTML;
		button.innerHTML = `<span class="spinner"></span><span>Working…</span>`;

		try {
			await onSubmit(new FormData(form));
			closeModal();
		} catch (error) {
			errorElement.textContent = errorWithCode(error);
			errorElement.hidden = false;
			button.disabled = false;
			button.innerHTML = original;
		}
	});

	setTimeout(() => form.querySelector('input, select, textarea')?.focus(), 40);
}

function closeModal() {
	const root = $('#modal-root');
	if (root) root.innerHTML = '';
	document.body.classList.remove('modal-open');
}

/* ── Modals: customers, accounts, money ───────────────────────────────── */

function openCustomerModal() {
	openModal({
		title: 'New customer',
		description: 'The identity that owns accounts and postings.',
		submitLabel: 'Create customer',
		submitIcon: 'users',
		body: `<div class="field-row">
				<div class="field"><label class="label" for="cust-first">First name</label><input class="input" id="cust-first" name="firstName" maxlength="80" placeholder="Asha" required></div>
				<div class="field"><label class="label" for="cust-last">Last name</label><input class="input" id="cust-last" name="lastName" maxlength="80" placeholder="Rao" required></div>
			</div>
			<div class="field"><label class="label" for="cust-email">Email</label><input class="input" id="cust-email" name="email" type="email" maxlength="255" placeholder="asha@example.com" required></div>`,
		onSubmit: async (data) => {
			const firstName = String(data.get('firstName') || '').trim();
			const lastName = String(data.get('lastName') || '').trim();
			const email = String(data.get('email') || '').trim();
			if (!firstName || !lastName || !email) throw new Error('Fill in first name, last name, and email.');
			await api('/customers', { method: 'POST', body: { firstName, lastName, email } });
			await refresh({ quiet: true });
			toast(`Customer ${firstName} ${lastName} created.`);
		}
	});
}

function openAccountModal(customerId) {
	if (!state.customers.length) {
		toast('Create a customer first.', 'error');
		openCustomerModal();
		return;
	}

	const selected = customerId || state.customers[0].id;
	openModal({
		title: 'Open account',
		description: 'An account and its ledger liability sub-account are created together.',
		submitLabel: 'Open account',
		submitIcon: 'wallet',
		body: `<div class="field">
				<label class="label" for="acct-customer">Customer</label>
				<select class="input" id="acct-customer" name="customerId">${state.customers.map((customer) => `<option value="${esc(customer.id)}" ${customer.id === selected ? 'selected' : ''}>${esc(customer.firstName)} ${esc(customer.lastName)} · ${esc(customer.email)}</option>`).join('')}</select>
			</div>
			<div class="field-row">
				<div class="field"><label class="label" for="acct-type">Account type</label><select class="input" id="acct-type" name="type"><option value="CHECKING">Checking</option><option value="SAVINGS">Savings</option></select></div>
				<div class="field"><label class="label" for="acct-currency">Currency</label><select class="input" id="acct-currency" name="currency"><option value="INR">INR</option><option value="USD">USD</option><option value="EUR">EUR</option></select></div>
			</div>
			<p class="form-note">${icon('book')} The GL code equals the account number, so every posting is traceable to one customer.</p>`,
		onSubmit: async (data) => {
			const { data: account } = await api('/accounts', {
				method: 'POST',
				body: {
					customerId: String(data.get('customerId')),
					type: String(data.get('type')),
					currency: String(data.get('currency'))
				}
			});
			await refresh({ quiet: true });
			toast(`Account ${account.accountNumber} opened.`);
			location.hash = `#/accounts/${account.id}`;
		}
	});
}

function openMoneyModal(accountId, kind) {
	const account = accountById(accountId);
	if (!account) {
		toast('Account not found.', 'error');
		return;
	}
	const isDeposit = kind === 'deposit';
	const endpoint = isDeposit ? 'deposits' : 'withdrawals';

	openModal({
		title: isDeposit ? 'Deposit money' : 'Withdraw money',
		description: isDeposit ? 'Debits cash and credits the customer deposit liability.' : 'Debits the customer deposit liability and credits cash.',
		submitLabel: isDeposit ? 'Post deposit' : 'Post withdrawal',
		submitIcon: isDeposit ? 'deposit' : 'withdraw',
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Account</span><strong class="mono">${esc(account.accountNumber)}</strong></div>
				<div class="kv"><span>Customer</span><strong>${esc(customerName(account.customerId))}</strong></div>
				<div class="kv"><span>Ledger balance</span><strong>${money(account.balance, account.currency)}</strong></div>
				<div class="kv"><span>Available</span><strong>${money(account.availableBalance ?? account.balance, account.currency)}</strong></div>
				${Number(account.heldAmount) ? `<div class="kv"><span>Held</span><strong>${money(account.heldAmount, account.currency)}</strong></div>` : ''}
			</div>
			<div class="field">
				<label class="label" for="move-amount">Amount</label>
				<div class="input-prefix"><span class="prefix">₹</span><input class="input" id="move-amount" name="amount" type="number" min="0.01" step="0.01" inputmode="decimal" placeholder="0.00" required></div>
			</div>
			<div class="field">
				<label class="label" for="move-description">Description</label>
				<input class="input" id="move-description" name="description" maxlength="200" placeholder="${isDeposit ? 'Opening deposit' : 'ATM withdrawal'}">
			</div>`,
		onSubmit: async (data) => {
			const amount = Number(data.get('amount'));
			if (!Number.isFinite(amount) || amount <= 0) throw new Error('Enter an amount greater than zero.');
			const description = String(data.get('description') || '').trim() || null;
			const { data: posting } = await api(`/accounts/${account.id}/${endpoint}`, {
				method: 'POST',
				body: { amount, description }
			});
			state.statementId = null;
			await refresh({ quiet: true });
			toast(`${isDeposit ? 'Deposit' : 'Withdrawal'} posted · new balance ${money(posting.balance, account.currency)}.`);
		}
	});
}

function openAdjustmentModal(accountId) {
	const account = accountById(accountId);
	if (!account) {
		toast('Account not found.', 'error');
		return;
	}

	openModal({
		title: 'Manual adjustment',
		description: 'Post a balanced correction against GL 1990 Adjustment Suspense with a reason code.',
		submitLabel: 'Post adjustment',
		submitIcon: 'sliders',
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Account</span><strong class="mono">${esc(account.accountNumber)}</strong></div>
				<div class="kv"><span>Customer</span><strong>${esc(customerName(account.customerId))}</strong></div>
				<div class="kv"><span>Ledger balance</span><strong>${money(account.balance, account.currency)}</strong></div>
				<div class="kv"><span>Available</span><strong>${money(account.availableBalance ?? account.balance, account.currency)}</strong></div>
			</div>
			<div class="field-row">
				<div class="field">
					<label class="label" for="adj-direction">Direction</label>
					<select class="input" id="adj-direction" name="direction">
						<option value="CREDIT">Credit (increase balance)</option>
						<option value="DEBIT">Debit (decrease balance)</option>
					</select>
				</div>
				<div class="field">
					<label class="label" for="adj-amount">Amount</label>
					<div class="input-prefix"><span class="prefix">₹</span><input class="input" id="adj-amount" name="amount" type="number" min="0.01" step="0.01" inputmode="decimal" placeholder="0.00" required></div>
				</div>
			</div>
			<div class="field">
				<label class="label" for="adj-reason">Reason code</label>
				<select class="input" id="adj-reason" name="reasonCode">${reasonOptions('CUSTOMER_REQUEST')}</select>
			</div>
			<div class="field">
				<label class="label" for="adj-description">Note (optional)</label>
				<input class="input" id="adj-description" name="description" maxlength="200" placeholder="Correcting entry note">
			</div>
			<p class="form-note">${icon('book')} A credit debits 1990 and credits the customer deposit account. A debit mirrors that and needs sufficient balance.</p>`,
		onSubmit: async (data) => {
			const direction = String(data.get('direction') || 'CREDIT');
			const amount = Number(data.get('amount'));
			if (!Number.isFinite(amount) || amount <= 0) throw new Error('Enter an amount greater than zero.');
			const reasonCode = String(data.get('reasonCode') || '');
			const description = String(data.get('description') || '').trim() || null;
			const { data: entry } = await api(`/accounts/${accountId}/adjustments`, {
				method: 'POST',
				body: { direction, amount, reasonCode, description }
			});
			state.statementId = null;
			await refresh({ quiet: true });
			const updated = accountById(accountId);
			toast(`Adjustment ${entry.reference} posted${updated ? ` · new balance ${money(updated.balance, updated.currency)}` : ''}.`);
		}
	});
}

function openReversalModal(entryId) {
	const entry = state.journal.find((item) => item.id === entryId);
	if (!entry) {
		toast('Journal entry not found. Refresh and try again.', 'error');
		return;
	}

	openModal({
		title: 'Reverse / void entry',
		description: 'Posts an opposite REVERSAL entry. The original stays in the ledger and can never be reversed twice.',
		submitLabel: 'Post reversal',
		submitIcon: 'undo',
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Entry</span><strong class="mono">${esc(entry.reference)}</strong></div>
				<div class="kv"><span>Type</span><strong>${esc(kindLabel(entry.kind))}</strong></div>
				<div class="kv"><span>Amount</span><strong>${money(entryAmount(entry))}</strong></div>
				<div class="kv"><span>Description</span><strong>${esc(entry.description || 'No description')}</strong></div>
			</div>
			<div class="field">
				<label class="label" for="rev-reason">Reason code</label>
				<select class="input" id="rev-reason" name="reasonCode">${reasonOptions()}</select>
			</div>
			<div class="field">
				<label class="label" for="rev-description">Note (optional)</label>
				<input class="input" id="rev-description" name="description" maxlength="200" placeholder="Why this entry is being reversed">
			</div>
			<p class="form-note">${icon('alert')} Every debit and credit is mirrored. If the original funds were already spent, the account balance can go negative.</p>`,
		onSubmit: async (data) => {
			const reasonCode = String(data.get('reasonCode') || '');
			const description = String(data.get('description') || '').trim() || null;
			const { data: reversal } = await api(`/journal-entries/${entryId}/reverse`, {
				method: 'POST',
				body: { reasonCode, description }
			});
			state.ledgerTab = 'journal';
			state.openEntry = reversal.id;
			state.statementId = null;
			await refresh({ quiet: true });
			if (location.hash !== '#/ledger') location.hash = '#/ledger';
			toast(`Reversal ${reversal.reference} posted.`);
		}
	});
}

/* ── Demo data & utility actions ──────────────────────────────────────── */

const STATUS_ACTIONS = {
	freeze: {
		path: 'freeze',
		title: 'Freeze account',
		description: 'A frozen account rejects every posting, hold and reversal until it is unfrozen.',
		submitLabel: 'Freeze account',
		submitIcon: 'lock',
		done: 'Account frozen'
	},
	unfreeze: {
		path: 'unfreeze',
		title: 'Unfreeze account',
		description: 'Restores the account to ACTIVE so movements and holds can resume.',
		submitLabel: 'Unfreeze account',
		submitIcon: 'shield',
		done: 'Account unfrozen'
	},
	dormant: {
		path: 'dormant',
		title: 'Mark account dormant',
		description: 'Dormant accounts reject postings and holds until they are reactivated.',
		submitLabel: 'Mark dormant',
		submitIcon: 'moon',
		done: 'Account marked dormant'
	},
	reactivate: {
		path: 'reactivate',
		title: 'Reactivate account',
		description: 'Returns a dormant account to ACTIVE.',
		submitLabel: 'Reactivate account',
		submitIcon: 'sun',
		done: 'Account reactivated'
	},
	close: {
		path: 'close',
		title: 'Close account',
		description: 'Closing is terminal. The ledger balance must be zero and all holds must be released first.',
		submitLabel: 'Close account',
		submitIcon: 'x',
		done: 'Account closed'
	}
};

function openStatusModal(accountId, action) {
	const account = accountById(accountId);
	const config = STATUS_ACTIONS[action];
	if (!account || !config) {
		toast('Account not found.', 'error');
		return;
	}
	const warning = action === 'close'
		? `<p class="form-note">${icon('alert')} Closing cannot be undone. Closed accounts reject deposits, withdrawals, transfers, adjustments, holds and reversals.</p>`
		: `<p class="form-note">${icon('shield')} The transition is recorded in the audit trail with your operator name and reason.</p>`;

	openModal({
		title: config.title,
		description: config.description,
		submitLabel: config.submitLabel,
		submitIcon: config.submitIcon,
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Account</span><strong class="mono">${esc(account.accountNumber)}</strong></div>
				<div class="kv"><span>Customer</span><strong>${esc(customerName(account.customerId))}</strong></div>
				<div class="kv"><span>Status</span>${statusPill(account.status)}</div>
				<div class="kv"><span>Balance</span><strong>${money(account.balance, account.currency)}</strong></div>
				<div class="kv"><span>Available</span><strong>${money(account.availableBalance ?? account.balance, account.currency)}</strong></div>
				<div class="kv"><span>Held</span><strong>${money(account.heldAmount ?? 0, account.currency)}</strong></div>
			</div>
			<div class="field">
				<label class="label" for="status-reason">Reason</label>
				<input class="input" id="status-reason" name="reason" maxlength="200" placeholder="Why this status change is needed" required>
			</div>
			${warning}`,
		onSubmit: async (data) => {
			const reason = String(data.get('reason') || '').trim();
			if (!reason) throw new Error('Reason is required.');
			await api(`/accounts/${accountId}/${config.path}`, {
				method: 'POST',
				body: { reason }
			});
			state.statementId = null;
			state.holdsId = null;
			await refresh({ quiet: true });
			toast(`${config.done}.`);
		}
	});
}

function openHoldModal(accountId) {
	const account = accountById(accountId);
	if (!account) {
		toast('Account not found.', 'error');
		return;
	}
	openModal({
		title: 'Place hold',
		description: 'Reserves funds without posting a journal entry. Available balance drops immediately.',
		submitLabel: 'Place hold',
		submitIcon: 'lock',
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Account</span><strong class="mono">${esc(account.accountNumber)}</strong></div>
				<div class="kv"><span>Customer</span><strong>${esc(customerName(account.customerId))}</strong></div>
				<div class="kv"><span>Ledger balance</span><strong>${money(account.balance, account.currency)}</strong></div>
				<div class="kv"><span>Available</span><strong>${money(account.availableBalance ?? account.balance, account.currency)}</strong></div>
			</div>
			<div class="field">
				<label class="label" for="hold-amount">Hold amount</label>
				<div class="input-prefix"><span class="prefix">₹</span><input class="input" id="hold-amount" name="amount" type="number" min="0.01" step="0.01" inputmode="decimal" placeholder="0.00" required></div>
			</div>
			<div class="field">
				<label class="label" for="hold-reason">Reason</label>
				<input class="input" id="hold-reason" name="reason" maxlength="200" placeholder="Loan collateral, card pre-authorisation, dispute" required>
			</div>
			<p class="form-note">${icon('shield')} Holds reduce available balance for withdrawals, outgoing transfers, debit adjustments and further holds. The ledger balance and trial balance do not change.</p>`,
		onSubmit: async (data) => {
			const amount = Number(data.get('amount'));
			const reason = String(data.get('reason') || '').trim();
			if (!Number.isFinite(amount) || amount <= 0) throw new Error('Enter an amount greater than zero.');
			if (!reason) throw new Error('Reason is required.');
			await api(`/accounts/${accountId}/holds`, {
				method: 'POST',
				body: { amount, reason }
			});
			state.statementId = null;
			state.holdsId = null;
			await refresh({ quiet: true });
			toast(`Hold of ${money(amount, account.currency)} placed.`);
		}
	});
}

function openReleaseHoldModal(holdId, accountId) {
	const account = accountById(accountId);
	const hold = state.holdsId === accountId ? state.holds.find((item) => item.id === holdId) : null;
	if (!account || !hold) {
		toast('Hold not found. Refresh and try again.', 'error');
		return;
	}
	openModal({
		title: 'Release hold',
		description: 'Releases the reserve and restores available balance. No journal entry is posted.',
		submitLabel: 'Release hold',
		submitIcon: 'check',
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Account</span><strong class="mono">${esc(account.accountNumber)}</strong></div>
				<div class="kv"><span>Hold amount</span><strong>${money(hold.amount, account.currency)}</strong></div>
				<div class="kv"><span>Reason</span><strong>${esc(hold.reason)}</strong></div>
				<div class="kv"><span>Placed</span><strong>${formatDate(hold.createdAt, true)}</strong></div>
			</div>
			<div class="field">
				<label class="label" for="release-reason">Release note (optional)</label>
				<input class="input" id="release-reason" name="reason" maxlength="200" placeholder="Why the hold is being released">
			</div>
			<p class="form-note">${icon('shield')} A released hold cannot be released again.</p>`,
		onSubmit: async (data) => {
			const reason = String(data.get('reason') || '').trim();
			await api(`/holds/${holdId}/release`, {
				method: 'POST',
				body: reason ? { reason } : {}
			});
			state.statementId = null;
			state.holdsId = null;
			await refresh({ quiet: true });
			const updated = accountById(accountId);
			toast(`Hold released · available ${money(updated?.availableBalance ?? 0, account.currency)}.`);
		}
	});
}

function openFeeModal(accountId) {
	const account = accountById(accountId);
	if (!account) {
		toast('Account not found.', 'error');
		return;
	}
	openModal({
		title: 'Charge fee',
		description: 'Debits the customer account and credits 4000 Fee Income using available balance.',
		submitLabel: 'Charge fee',
		submitIcon: 'chart',
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Account</span><strong class="mono">${esc(account.accountNumber)}</strong></div>
				<div class="kv"><span>Customer</span><strong>${esc(customerName(account.customerId))}</strong></div>
				<div class="kv"><span>Ledger balance</span><strong>${money(account.balance, account.currency)}</strong></div>
				<div class="kv"><span>Available</span><strong>${money(account.availableBalance ?? account.balance, account.currency)}</strong></div>
			</div>
			<div class="field">
				<label class="label" for="fee-amount">Fee amount</label>
				<div class="input-prefix"><span class="prefix">&#8377;</span><input class="input" id="fee-amount" name="amount" type="number" min="0.01" step="0.01" inputmode="decimal" placeholder="0.00" required></div>
			</div>
			<div class="field">
				<label class="label" for="fee-description">Description</label>
				<input class="input" id="fee-description" name="description" maxlength="200" placeholder="Monthly maintenance fee">
			</div>
			<p class="form-note">${icon('book')} Posts DEBIT customer account / CREDIT 4000 Fee Income. Holds reduce available balance, so reserved funds cannot cover the fee.</p>`,
		onSubmit: async (data) => {
			const amount = Number(data.get('amount'));
			if (!Number.isFinite(amount) || amount <= 0) throw new Error('Enter an amount greater than zero.');
			const description = String(data.get('description') || '').trim() || null;
			const { data: entry } = await api(`/accounts/${accountId}/fees`, {
				method: 'POST',
				body: { amount, description }
			});
			state.statementId = null;
			await refresh({ quiet: true });
			const updated = accountById(accountId);
			toast(`Fee ${entry.reference} charged${updated ? ` - new balance ${money(updated.balance, updated.currency)}` : ''}.`);
		}
	});
}

function openInterestRateModal(accountId) {
	const account = accountById(accountId);
	if (!account) {
		toast('Account not found.', 'error');
		return;
	}
	const current = Number(account.interestRate || 0);
	openModal({
		title: 'Set interest rate',
		description: 'Annual savings rate used by the daily accrual. Set 0 to stop accruing.',
		submitLabel: 'Save rate',
		submitIcon: 'sliders',
		body: `<div class="card tint" style="padding:16px;margin-bottom:18px">
				<div class="kv"><span>Account</span><strong class="mono">${esc(account.accountNumber)}</strong></div>
				<div class="kv"><span>Type</span><strong>${esc(account.type)}</strong></div>
				<div class="kv"><span>Current rate</span><strong>${current.toFixed(4)}% p.a.</strong></div>
			</div>
			<div class="field">
				<label class="label" for="rate-percent">Annual rate (% per year)</label>
				<input class="input" id="rate-percent" name="annualRatePercent" type="number" min="0" max="100" step="0.0001" inputmode="decimal" value="${current.toFixed(4)}" required>
			</div>
			<p class="form-note">${icon('book')} Only ACTIVE SAVINGS accounts with a positive rate accrue. Daily interest = balance x rate / 36500, rounded to two decimals.</p>`,
		onSubmit: async (data) => {
			const annualRatePercent = Number(data.get('annualRatePercent'));
			if (!Number.isFinite(annualRatePercent) || annualRatePercent < 0 || annualRatePercent > 100) {
				throw new Error('Enter a rate between 0 and 100.');
			}
			await api(`/accounts/${accountId}/interest-rate`, {
				method: 'PATCH',
				body: { annualRatePercent }
			});
			await refresh({ quiet: true });
			toast(`Interest rate set to ${annualRatePercent.toFixed(4)}% p.a.`);
		}
	});
}

function openAccrualModal() {
	const today = new Date().toISOString().slice(0, 10);
	openModal({
		title: 'Run interest accrual',
		description: 'Posts daily interest for every eligible ACTIVE savings account on the chosen UTC date. Repeated dates post nothing new.',
		submitLabel: 'Run accrual',
		submitIcon: 'clock',
		body: `<div class="field">
				<label class="label" for="accrual-date">Accrual date (UTC)</label>
				<input class="input" id="accrual-date" name="date" type="date" value="${today}" max="${today}" required>
			</div>
			<p class="form-note">${icon('clock')} The scheduler runs the same job daily at 00:05 UTC. Each account/date pair is posted at most once.</p>`,
		onSubmit: async (data) => {
			const date = String(data.get('date') || '').trim();
			if (!date) throw new Error('Choose an accrual date.');
			const { data: result } = await api('/interest/accruals', {
				method: 'POST',
				body: { date }
			});
			await refresh({ quiet: true });
			const count = Number(result?.accountsAccrued || 0);
			const total = Number(result?.totalAccrued || 0);
			toast(count > 0
				? `Interest accrual ${result.accrualDate}: ${plural(count, 'account')} accrued ${money(total)}.`
				: `No new accruals for ${result?.accrualDate || date} (already posted or no eligible accounts).`);
		}
	});
}

async function seedDemo() {
	const buttons = $$('[data-action="seed"]');
	buttons.forEach((button) => {
		button.disabled = true;
		button.innerHTML = `<span class="spinner dark"></span> Seeding…`;
	});

	try {
		const suffix = Date.now().toString(36);
		const asha = (await api('/customers', {
			method: 'POST',
			body: { firstName: 'Asha', lastName: 'Rao', email: `asha.${suffix}@example.com` }
		})).data;
		const vikram = (await api('/customers', {
			method: 'POST',
			body: { firstName: 'Vikram', lastName: 'Shah', email: `vikram.${suffix}@example.com` }
		})).data;

		const checking = (await api('/accounts', {
			method: 'POST',
			body: { customerId: asha.id, type: 'CHECKING', currency: 'INR' }
		})).data;
		const savings = (await api('/accounts', {
			method: 'POST',
			body: { customerId: vikram.id, type: 'SAVINGS', currency: 'INR' }
		})).data;

		await api(`/accounts/${checking.id}/deposits`, {
			method: 'POST',
			body: { amount: 25000, description: 'Opening deposit' }
		});
		await api(`/accounts/${savings.id}/deposits`, {
			method: 'POST',
			body: { amount: 12500, description: 'Opening deposit' }
		});
		await api('/transfers', {
			method: 'POST',
			body: {
				fromAccountId: checking.id,
				toAccountId: savings.id,
				amount: 4200,
				description: 'Monthly savings'
			},
			headers: { 'Idempotency-Key': crypto.randomUUID() }
		});

		state.statementId = null;
		await refresh({ quiet: true });
		toast('Demo ledger seeded — two funded accounts and a transfer are live.');
		location.hash = '#/overview';
	} catch (error) {
		toast(errorWithCode(error), 'error');
		render();
	}
}

async function replayTransfer() {
	const last = state.lastTransfer;
	if (!last) return;
	try {
		const { data, status } = await api('/transfers', {
			method: 'POST',
			body: last.payload,
			headers: { 'Idempotency-Key': last.key }
		});
		state.lastTransfer = { ...last, result: data, status };
		await refresh({ quiet: true });
		toast('Replay confirmed — the original entry was returned, with no double spend.');
	} catch (error) {
		toast(errorWithCode(error), 'error');
	}
}

async function copyText(text) {
	if (!text) return;
	try {
		await navigator.clipboard.writeText(text);
		toast('Copied to clipboard.');
	} catch {
		toast('Copy failed — select the value manually.', 'error');
	}
}

function downloadTrialBalance() {
	if (!state.trial) return;
	const blob = new Blob([JSON.stringify(state.trial, null, 2)], { type: 'application/json' });
	const url = URL.createObjectURL(blob);
	const anchor = document.createElement('a');
	anchor.href = url;
	anchor.download = `trial-balance-${new Date().toISOString().slice(0, 10)}.json`;
	document.body.appendChild(anchor);
	anchor.click();
	anchor.remove();
	URL.revokeObjectURL(url);
	toast('Trial balance downloaded.');
}

/* ── Toasts & boot ─────────────────────────────────────────────────────── */

function toast(message, kind = 'success') {
	const root = $('#toasts');
	if (!root) return;
	const element = document.createElement('div');
	element.className = `toast ${kind === 'error' ? 'error' : ''}`;
	element.innerHTML = `<span class="toast-dot"></span><span>${esc(message)}</span>`;
	root.appendChild(element);
	setTimeout(() => {
		element.style.opacity = '0';
		element.style.transform = 'translateY(6px)';
		element.style.transition = 'opacity .2s ease, transform .2s ease';
		setTimeout(() => element.remove(), 220);
	}, 4200);
}

async function init() {
	state.theme = localStorage.getItem('aastha.theme') || 'dark';
	document.documentElement.dataset.theme = state.theme;
	hydrateStaticIcons();
	applyTheme();

	$('#theme-toggle')?.addEventListener('click', toggleTheme);
	$('#auth-form')?.addEventListener('submit', submitSignIn);
	$('#sign-out')?.addEventListener('click', signOut);
	document.addEventListener('click', onGlobalClick);
	document.addEventListener('keydown', onKeydown);
	window.addEventListener('hashchange', render);

	if (!location.hash) history.replaceState(null, '', '#/overview');

	$('#auth-user').value = localStorage.getItem(AUTH_USER_STORAGE) || '';
	const status = await fetch(`${API}/auth/status`, { credentials: 'same-origin' })
		.then((response) => (response.ok ? response.json() : { authRequired: false }))
		.catch(() => ({ authRequired: false }));
	state.authRequired = Boolean(status.authRequired);
	if (state.authRequired) {
		if (!status.authenticated || !status.user) {
			showSignIn();
			return;
		}
		state.user = status.user;
		hideSignIn();
	}

	await refresh({ quiet: true });
}

document.addEventListener('DOMContentLoaded', init);
