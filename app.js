const sidebar = document.getElementById('sidebar');
const menuButton = document.getElementById('menuButton');
const modalBackdrop = document.getElementById('modalBackdrop');
const collectionModalBackdrop = document.getElementById('collectionModalBackdrop');
const binForm = document.getElementById('binForm');
const collectionForm = document.getElementById('collectionForm');
const toast = document.getElementById('toast');
const pageTitle = document.getElementById('pageTitle');
const overviewPage = document.getElementById('overviewPage');
const otherPage = document.getElementById('otherPage');
const loginScreen = document.getElementById('loginScreen');
const appShell = document.getElementById('appShell');
const authError = document.getElementById('authError');
const nameField = document.getElementById('nameField');
const authSubmit = document.getElementById('authSubmit');
const collectionRange = document.getElementById('collectionRange');
const categories = ['Organic', 'Recyclable', 'Plastic', 'Other'];
const localFileProtocol = window.location.protocol === 'file:';
const localFileMessage = 'EcoTrack was opened as a local file. It cannot sign in or save records this way. Start MySQL, run "mvn spring-boot:run" from the project folder, then open http://localhost:8080. If that port is busy, set PORT=8081 first and open http://localhost:8081.';
const categoryClasses = {
  Organic: 'organic',
  Recyclable: 'recyclable',
  Plastic: 'plastic',
  Other: 'other'
};
const categoryColors = {
  Organic: '#51a978',
  Recyclable: '#62a6d9',
  Plastic: '#e6b45d',
  Other: '#a99bc9'
};
const pageCopy = {
  Collectors: 'Collector availability is managed by your EcoTrack administrator.',
  Reports: 'Collection totals and category breakdowns are available in the Overview.',
  Settings: 'Account and organization settings are managed by your administrator.'
};

let authMode = 'login';
let currentOperator = null;
let bins = [];
let collectors = [];
let recentCollections = [];
let pendingBin = null;

function showToast(message) {
  toast.querySelector('p').textContent = message;
  toast.hidden = false;
  toast.classList.add('show');
  window.clearTimeout(showToast.timer);
  showToast.timer = window.setTimeout(() => {
    toast.classList.remove('show');
    toast.hidden = true;
  }, 3200);
}

function readCookie(name) {
  const cookie = document.cookie.split('; ').find(value => value.startsWith(`${name}=`));
  return cookie ? decodeURIComponent(cookie.slice(name.length + 1)) : '';
}

async function api(path, options) {
  if (localFileProtocol) throw new Error(localFileMessage);

  const request = options || {};
  const method = (request.method || 'GET').toUpperCase();
  const headers = new Headers(request.headers || {});

  if (request.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    let csrfToken = readCookie('XSRF-TOKEN');
    if (!csrfToken) {
      await fetch('/api/auth/csrf', { credentials: 'same-origin' });
      csrfToken = readCookie('XSRF-TOKEN');
    }
    if (!csrfToken) throw new Error('Could not initialize secure requests. Refresh and try again.');
    headers.set('X-XSRF-TOKEN', csrfToken);
  }

  const response = await fetch(path, {
    ...request,
    method,
    headers,
    credentials: 'same-origin'
  });
  if (response.status === 204) return null;

  const contentType = response.headers.get('content-type') || '';
  let result = null;
  if (contentType.includes('application/json')) {
    result = await response.json();
  } else {
    result = await response.text();
  }

  if (!response.ok) {
    const message = result && typeof result === 'object' && result.message
      ? result.message
      : `Request failed (${response.status}).`;
    const error = new Error(message);
    error.status = response.status;
    throw error;
  }
  return result;
}

function escapeHtml(value) {
  const element = document.createElement('span');
  element.textContent = String(value);
  return element.innerHTML;
}

function formatKg(value) {
  return `${Number(value || 0).toLocaleString(undefined, { maximumFractionDigits: 2 })} kg`;
}

function formatDateTime(value) {
  return new Intl.DateTimeFormat(undefined, {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit'
  }).format(new Date(value));
}

function priorityFor(fill) {
  if (fill >= 85) return { label: 'Urgent', className: 'priority-urgent' };
  if (fill >= 70) return { label: 'Due soon', className: 'priority-soon' };
  if (fill === 0) return { label: 'Serviced', className: 'priority-new' };
  return { label: 'On track', className: 'priority-normal' };
}

function renderBins() {
  const table = document.getElementById('binsTable');
  table.innerHTML = bins.map(bin => {
    const fill = Number(bin.fill);
    const priority = priorityFor(fill);
    const fillClass = fill >= 85 ? 'high' : fill >= 70 ? 'medium' : '';
    const categoryClass = categoryClasses[bin.category] || 'other';
    return `<tr>
      <td><strong>#${escapeHtml(bin.id)}</strong></td>
      <td>${escapeHtml(bin.location)}</td>
      <td><span class="category-pill ${categoryClass}-pill"><i></i> ${escapeHtml(bin.category)}</span></td>
      <td class="fill-cell"><div class="fill-copy"><span>Capacity used</span><strong>${fill.toLocaleString(undefined, { maximumFractionDigits: 1 })}%</strong></div><div class="fill-track"><span class="${fillClass}" style="width:${Math.min(fill, 100)}%"></span></div></td>
      <td><span class="priority-tag ${priority.className}">${priority.label}</span></td>
      <td><div class="bin-actions">
        <input class="fill-input" type="number" min="0" max="100" step="0.1" value="${fill}" aria-label="Fill level for ${escapeHtml(bin.id)}" data-fill-value="${escapeHtml(bin.id)}">
        <button class="update-fill-button" data-update-fill="${escapeHtml(bin.id)}">Update</button>
        <button class="pickup-button" data-pickup="${escapeHtml(bin.id)}" ${fill === 0 ? 'disabled' : ''}>${fill === 0 ? 'No pickup due' : 'Log pickup'}</button>
      </div></td>
    </tr>`;
  }).join('');

  table.querySelectorAll('[data-pickup]').forEach(button => {
    button.addEventListener('click', () => openCollectionModal(button.dataset.pickup));
  });
  table.querySelectorAll('[data-update-fill]').forEach(button => {
    button.addEventListener('click', () => updateFillLevel(
      button.dataset.updateFill,
      button.closest('tr').querySelector('[data-fill-value]')));
  });
  applySearch();
}

function renderRecentCollections() {
  document.getElementById('collectionsTable').innerHTML = recentCollections.map(collection => {
    const categoryClass = categoryClasses[collection.category] || 'other';
    const initials = collection.collector.split(/\s+/).map(part => part[0]).join('').slice(0, 2).toUpperCase();
    const weight = collection.weightKg == null ? 'Not recorded' : formatKg(collection.weightKg);
    return `<tr>
      <td><strong>#${escapeHtml(collection.binId)}</strong></td>
      <td>${escapeHtml(collection.location)}</td>
      <td><span class="category-pill ${categoryClass}-pill"><i></i> ${escapeHtml(collection.category)}</span></td>
      <td>${escapeHtml(weight)}</td>
      <td><span class="collector"><span class="mini-avatar a1">${escapeHtml(initials)}</span> ${escapeHtml(collection.collector)}</span></td>
      <td><span class="status-pill completed">${escapeHtml(collection.status)} · ${escapeHtml(formatDateTime(collection.collectedAt))}</span></td>
      <td></td>
    </tr>`;
  }).join('');
  applySearch();
}

function renderDashboard(data) {
  document.getElementById('totalBins').textContent = data.totalBins;
  document.getElementById('pickupsToday').textContent = data.pickupsToday;
  document.getElementById('urgentBins').textContent = data.urgentPickups;
  document.getElementById('activeCollectors').innerHTML =
    `<span>${data.activeCollectors}</span> <span class="status-small"><i></i> On route</span>`;

  document.getElementById('todayLabel').textContent =
    `${new Intl.DateTimeFormat(undefined, { weekday: 'long', month: 'long', day: 'numeric' }).format(new Date())} · Prioritize bins at 85% capacity or higher`;
  document.getElementById('collectedValue').textContent = formatKg(data.rangeTotalKg);

  const dailyTotals = data.dailyTotals;
  const maximumWeight = Math.max(0, ...dailyTotals.map(day => Number(day.weightKg)));
  const chartMaximum = Math.max(250, Math.ceil(maximumWeight / 250) * 250);
  const barGroups = document.querySelectorAll('.bar-group');
  dailyTotals.forEach((day, index) => {
    const group = barGroups[index];
    const amount = Number(day.weightKg);
    const date = new Date(`${day.day}T12:00:00`);
    group.querySelector('.bar').style.height = `${(amount / chartMaximum) * 100}%`;
    group.querySelector('.bar').title = `${formatKg(amount)} collected`;
    group.querySelector('span').textContent = new Intl.DateTimeFormat(undefined, { weekday: 'short' }).format(date);
  });
  const yLabels = document.querySelectorAll('.y-labels span');
  [chartMaximum, chartMaximum * 2 / 3, chartMaximum / 3, 0].forEach((value, index) => {
    yLabels[index].textContent = value === 0 ? '0' : value >= 1000
      ? `${(value / 1000).toLocaleString(undefined, { maximumFractionDigits: 1 })}k`
      : Math.round(value).toString();
  });

  const categoryTotals = data.categoryTotals;
  const totalCategoryWeight = categoryTotals.reduce((sum, item) => sum + Number(item.weightKg), 0);
  let currentPercent = 0;
  const gradient = categoryTotals.map(item => {
    const start = currentPercent;
    currentPercent += totalCategoryWeight
      ? Number(item.weightKg) / totalCategoryWeight * 100
      : 0;
    return `${categoryColors[item.category]} ${start}% ${currentPercent}%`;
  });
  document.querySelector('.donut').style.background = totalCategoryWeight
    ? `conic-gradient(${gradient.join(', ')})`
    : 'conic-gradient(#e9efeb 0 100%)';
  document.getElementById('categoryTotal').textContent = formatKg(totalCategoryWeight);
  document.getElementById('categoryLegend').innerHTML = categoryTotals.map(item => {
    const percent = totalCategoryWeight
      ? Math.round(Number(item.weightKg) / totalCategoryWeight * 100)
      : 0;
    const categoryClass = categoryClasses[item.category] || 'other';
    return `<div><span class="legend-dot ${categoryClass}"></span><span>${escapeHtml(item.category)}</span><strong>${percent}%</strong></div>`;
  }).join('');
}

async function loadWorkspaceData() {
  const range = collectionRange.value;
  const [binRows, collectorRows, collectionRows, dashboard] = await Promise.all([
    api('/api/bins'),
    api('/api/collectors'),
    api('/api/collections?limit=20'),
    api(`/api/dashboard?range=${encodeURIComponent(range)}`)
  ]);
  bins = binRows;
  collectors = collectorRows;
  recentCollections = collectionRows;
  renderBins();
  renderRecentCollections();
  renderDashboard(dashboard);
  renderCollectorOptions();
}

function renderCollectorOptions() {
  const select = document.getElementById('collectorSelect');
  select.innerHTML = collectors.map(collector =>
    `<option value="${collector.id}">${escapeHtml(collector.name)}</option>`).join('');
}

function applySearch() {
  const term = document.getElementById('globalSearch').value.trim().toLowerCase();
  document.querySelectorAll('#binsTable tr, #collectionsTable tr').forEach(row => {
    row.style.display = row.textContent.toLowerCase().includes(term) ? '' : 'none';
  });
}

function showAuthError(message) {
  authError.textContent = message;
  authError.hidden = false;
}

function setAuthMode(mode) {
  authMode = mode;
  const registering = mode === 'register';
  const nameInput = nameField.querySelector('input');
  nameField.hidden = !registering;
  nameInput.required = registering;
  document.getElementById('loginTitle').textContent = registering
    ? 'Create your operator account.'
    : 'Waste collection, under control.';
  document.querySelector('.login-copy').textContent = registering
    ? 'Create an account to manage bin capacity and record your team’s collections.'
    : 'Sign in to review pickup priorities, track bin capacity and keep your daily routes moving.';
  document.getElementById('authSwitchCopy').textContent = registering
    ? 'Already have an account?'
    : 'New to EcoTrack?';
  document.getElementById('authModeToggle').textContent = registering ? 'Sign in' : 'Create an account';
  document.getElementById('authSubmit').innerHTML = registering
    ? 'Create account <span>→</span>'
    : 'Sign in <span>→</span>';
  document.getElementById('loginForm').elements.password.autocomplete =
    registering ? 'new-password' : 'current-password';
  authError.hidden = true;
}

function enterWorkspace(operator) {
  currentOperator = operator;
  document.getElementById('operatorName').textContent = operator.name;
  loginScreen.hidden = true;
  appShell.classList.add('active');
  loadWorkspaceData().catch(error => {
    if (error.status === 401) {
      showLogin('Your session expired. Please sign in again.');
      return;
    }
    showToast(error.message || 'Unable to load operations from the database.');
  });
}

function showLogin(message) {
  appShell.classList.remove('active');
  loginScreen.hidden = false;
  setAuthMode('login');
  if (message) showAuthError(message);
}

function openBinModal() {
  modalBackdrop.classList.add('open');
  binForm.elements.id.focus();
}

function closeBinModal() {
  modalBackdrop.classList.remove('open');
  binForm.reset();
  binForm.elements.id.setCustomValidity('');
}

function openCollectionModal(binId) {
  const bin = bins.find(item => item.id === binId);
  if (!bin || Number(bin.fill) === 0) {
    showToast('This bin is no longer due for pickup.');
    return;
  }
  if (!collectors.length) {
    showToast('No active collectors are available to assign.');
    return;
  }
  pendingBin = bin;
  document.getElementById('collectionBinCopy').textContent =
    `${bin.id} · ${bin.location} · ${Number(bin.fill)}% full`;
  collectionForm.reset();
  renderCollectorOptions();
  collectionModalBackdrop.classList.add('open');
  document.getElementById('collectorSelect').focus();
}

function closeCollectionModal() {
  collectionModalBackdrop.classList.remove('open');
  collectionForm.reset();
  pendingBin = null;
}

function showPage(page) {
  document.querySelectorAll('.nav-item').forEach(navItem => navItem.classList.remove('active'));
  const selectedNav = document.querySelector(`.nav-item[data-page="${page}"]`);
  if (selectedNav) selectedNav.classList.add('active');
  pageTitle.textContent = page;
  sidebar.classList.remove('open');

  if (page === 'Overview') {
    overviewPage.classList.add('active');
    otherPage.classList.remove('active');
    window.scrollTo({ top: 0, behavior: 'smooth' });
    return;
  }

  if (page === 'Waste Bins' || page === 'Collections') {
    overviewPage.classList.add('active');
    otherPage.classList.remove('active');
    document.getElementById(page === 'Waste Bins' ? 'operationsCard' : 'collectionsCard')
      .scrollIntoView({ behavior: 'smooth', block: 'start' });
    return;
  }

  overviewPage.classList.remove('active');
  otherPage.classList.add('active');
  document.getElementById('placeholderTitle').textContent = page;
  document.getElementById('placeholderText').textContent = pageCopy[page];
  document.getElementById('placeholderButton').textContent = 'Back to overview';
}

document.getElementById('loginForm').addEventListener('submit', async event => {
  event.preventDefault();
  authError.hidden = true;
  const data = new FormData(event.currentTarget);
  const payload = {
    email: data.get('email').toString().trim(),
    password: data.get('password').toString()
  };
  const endpoint = authMode === 'register' ? '/api/auth/register' : '/api/auth/login';
  if (authMode === 'register') payload.name = data.get('name').toString().trim();

  try {
    const operator = await api(endpoint, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    enterWorkspace(operator);
  } catch (error) {
    showAuthError(error.message || 'Authentication failed. Please try again.');
  }
});

document.getElementById('authModeToggle').addEventListener('click', () => {
  setAuthMode(authMode === 'login' ? 'register' : 'login');
});

document.getElementById('signOutButton').addEventListener('click', async () => {
  try {
    await api('/api/auth/logout', { method: 'POST' });
    currentOperator = null;
    bins = [];
    collectors = [];
    recentCollections = [];
    showLogin();
    document.getElementById('loginForm').reset();
    showToast('You have signed out.');
  } catch (error) {
    showToast(error.message || 'Sign out failed.');
  }
});

document.getElementById('addBinButton').addEventListener('click', openBinModal);
document.getElementById('closeModal').addEventListener('click', closeBinModal);
document.getElementById('cancelModal').addEventListener('click', closeBinModal);
modalBackdrop.addEventListener('click', event => {
  if (event.target === modalBackdrop) closeBinModal();
});

binForm.addEventListener('submit', async event => {
  event.preventDefault();
  const data = new FormData(binForm);
  const id = data.get('id').toString().trim().replace(/^#/, '').toUpperCase();
  const payload = {
    id,
    location: data.get('location').toString().trim(),
    category: data.get('category').toString(),
    capacity: Number(data.get('capacity')),
    fill: Number(data.get('fill'))
  };

  try {
    await api('/api/bins', { method: 'POST', body: JSON.stringify(payload) });
    closeBinModal();
    await loadWorkspaceData();
    showToast(`Bin ${id} added to today's operations.`);
  } catch (error) {
    if (error.status === 409) {
      binForm.elements.id.setCustomValidity(error.message);
      binForm.elements.id.reportValidity();
      binForm.elements.id.addEventListener('input', () => binForm.elements.id.setCustomValidity(''), { once: true });
      return;
    }
    showToast(error.message || 'Unable to add this bin.');
  }
});

document.getElementById('closeCollectionModal').addEventListener('click', closeCollectionModal);
document.getElementById('cancelCollectionModal').addEventListener('click', closeCollectionModal);
collectionModalBackdrop.addEventListener('click', event => {
  if (event.target === collectionModalBackdrop) closeCollectionModal();
});

collectionForm.addEventListener('submit', async event => {
  event.preventDefault();
  if (!pendingBin) return;
  const data = new FormData(collectionForm);
  const weight = data.get('weightKg').toString().trim();
  const payload = {
    collectorId: Number(data.get('collectorId')),
    weightKg: weight ? Number(weight) : null
  };
  const binId = pendingBin.id;

  try {
    await api(`/api/bins/${encodeURIComponent(binId)}/collections`, {
      method: 'POST',
      body: JSON.stringify(payload)
    });
    closeCollectionModal();
    await loadWorkspaceData();
    showToast(`Pickup recorded for ${binId}.`);
  } catch (error) {
    showToast(error.message || 'Unable to record this pickup.');
  }
});

menuButton.addEventListener('click', () => sidebar.classList.toggle('open'));

document.querySelectorAll('.nav-item').forEach(item => {
  item.addEventListener('click', () => showPage(item.dataset.page));
});

document.querySelectorAll('[data-page-target]').forEach(button => {
  button.addEventListener('click', () => showPage(button.dataset.pageTarget));
});

collectionRange.addEventListener('change', () => {
  loadWorkspaceData().catch(error => showToast(error.message || 'Unable to refresh collection totals.'));
});

document.getElementById('notificationButton').addEventListener('click', event => {
  event.currentTarget.querySelector('.notification-dot')?.remove();
  showToast('You are all caught up');
});

document.getElementById('globalSearch').addEventListener('input', applySearch);
document.getElementById('placeholderButton').addEventListener('click', () => showPage('Overview'));

document.addEventListener('keydown', event => {
  if (event.key === 'Escape') {
    closeBinModal();
    closeCollectionModal();
  }
});

async function initializeApp() {
  if (localFileProtocol) {
    document.getElementById('loginForm').reset();
    document.querySelectorAll('#loginForm input, #loginForm button, #authModeToggle')
      .forEach(control => { control.disabled = true; });
    showLogin(localFileMessage);
    return;
  }

  try {
    await api('/api/auth/csrf');
    const operator = await api('/api/auth/me');
    enterWorkspace(operator);
  } catch (error) {
    if (error.status === 401) {
      showLogin();
      return;
    }
    showLogin('Cannot reach EcoTrack. Start the Java app and check the MySQL connection.');
  }
}

initializeApp();
