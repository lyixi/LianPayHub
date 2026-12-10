'use strict';

const byId = id => document.getElementById(id);
const fragment = location.hash.slice(1);
const handoffToken = /^[a-f0-9]{64}$/.test(fragment) ? fragment : '';
const preview = !handoffToken && new URLSearchParams(location.search).get('preview') === '1';
const storageKey = 'lph.accountPurchase';
let savedSession = {};
if (!preview) {
  try { savedSession = JSON.parse(sessionStorage.getItem(storageKey) || '{}') || {}; }
  catch (error) { /* The storefront can still run when browser storage is unavailable. */ }
}
if (handoffToken) {
  history.replaceState(null, '', location.pathname);
  savedSession = {token: handoffToken};
  saveSession();
}
const token = savedSession.token || '';
const money = cents => '¥' + (cents / 100).toFixed(2);
const pointAmount = new Intl.NumberFormat('zh-CN', {maximumFractionDigits: 6});
let order;
let busy = false;
let historyPage = 0;
let historyRevision = 0;
let pollTimer;
let pollUntil = Number(savedSession.pollUntil) || 0;
let refreshingOrder = false;
let storefront;
const pendingRequests = new Map(Object.entries(savedSession.pendingRequests || {}));

function saveSession() {
  try { sessionStorage.setItem(storageKey, JSON.stringify(savedSession)); }
  catch (error) { /* The storefront can still run when browser storage is unavailable. */ }
}

function savePendingRequests() {
  savedSession.pendingRequests = Object.fromEntries(pendingRequests);
  saveSession();
}

async function previewCatalog() {
  const query = new URLSearchParams(location.search);
  query.delete('preview');
  const response = await fetch('/admin/account-purchase/preview?' + query, {
    cache: 'no-store',
    headers: {Authorization: 'Bearer ' + (localStorage.getItem('lph_token') || '')}
  });
  const result = await response.json();
  if (!response.ok || result.code !== 0) throw new Error(result.message || '无法读取商城预览，请重新登录后台。');
  return result.data;
}

async function request(path = '', body, key) {
  const headers = {'X-Purchase-Session': token, 'Content-Type': 'application/json'};
  if (key) headers['Idempotency-Key'] = key;
  const response = await fetch('/public/account-purchase' + path, {
    method: body ? 'POST' : 'GET',
    cache: 'no-store',
    headers,
    body: body ? JSON.stringify(body) : undefined
  });
  const result = await response.json();
  if (!response.ok || result.code !== 0) {
    if (result.code === 1501) {
      clearTimeout(pollTimer);
      pollUntil = 0;
      savedSession = {};
      saveSession();
      byId('plans').replaceChildren();
      byId('pay-link').hidden = true;
      byId('status').textContent = result.message;
    }
    const error = new Error(result.message || '请求失败');
    error.code = result.code;
    throw error;
  }
  return result.data;
}

function node(tag, value) {
  const element = document.createElement(tag);
  element.textContent = value;
  return element;
}

async function load() {
  if (!preview && !/^[a-f0-9]{64}$/.test(token)) throw new Error('请从 APP 打开会员与 AI 点数页面。');
  const data = preview ? await previewCatalog() : await request();
  storefront = data;
  byId('preview-note').hidden = !preview;
  byId('app').textContent = data.appName;
  byId('title').textContent = data.title || '会员与 AI 点数';
  byId('subtitle').textContent = data.subtitle || '';
  byId('subtitle').hidden = !data.subtitle;
  if (!preview) {
    const member = data.membership;
    const name = !member.membershipType || member.membershipType === 'vip' ? 'VIP' : member.membershipType;
    const scope = member.scope === 'SHARED' ? '通用会员' : 'APP 专属会员';
    byId('membership').textContent = member.active
      ? name + ' · 等级 ' + (member.membershipLevel || 1) + ' · ' + scope
      : member.expireAt ? '当前无有效会员' : '未开通';
    if (member.expireAt) byId('membership').append(node('small', '到期时间 ' + displayDate(member.expireAt)));
    byId('balance').textContent = data.balancePoints;
    byId('account').hidden = false;
  }
  const online = (data.onlinePaymentChannels || []).includes('ALIPAY');
  const manual = !!data.manualPaymentInstructions;
  const supportsWap = (data.browserPaymentModes || []).includes('WAP');
  const mode = online ? (supportsWap && /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent) ? 'WAP' : 'PAGE') : null;
  byId('manual-payment').hidden = !manual;
  byId('manual-instructions').textContent = data.manualPaymentInstructions || '';
  byId('status').textContent = data.plans.length && (online || manual || preview) ? '' : '当前暂未开放购买。';
  byId('plans').replaceChildren();
  const pending = new Map();
  for (const item of data.pendingBrowserOrders || []) {
    if (item.canResume && !pending.has(item.planId)) pending.set(item.planId, item);
  }
  const sections = new Map();
  const products = new Map();
  for (const plan of data.plans) {
    const key = plan.productId ?? plan.type;
    if (!products.has(key)) products.set(key, []);
    products.get(key).push(plan);
  }
  for (const plans of products.values()) {
    const product = plans[0];
    const section = document.createElement('section');
    const grid = document.createElement('div');
    grid.className = 'plans';
    if (!sections.has(product.type)) {
      section.id = product.type === 'VIP' ? 'membership-plans' : 'points-plans';
      sections.set(product.type, section.id);
    }
    section.append(node('h2', product.productName || (product.type === 'VIP' ? '会员套餐' : 'AI 点数套餐')));
    if (product.productDescription) section.append(node('p', product.productDescription));
    if (product.productBenefits) section.append(node('p', product.productBenefits));
    section.append(grid);
    for (const plan of plans) {
      const article = document.createElement('article');
      const price = node('p', money(plan.priceCents));
      price.className = 'price';
      if (plan.originalPriceCents > plan.priceCents) price.append(node('del', money(plan.originalPriceCents)));
      const existing = pending.get(plan.id);
      const member = data.membership;
      const sameType = plan.type === 'VIP' && member?.active &&
        (member.membershipType || 'vip') === (plan.membershipType || 'vip') &&
        (member.membershipLevel || 1) === (plan.membershipLevel || 1) &&
        (member.scope === 'SHARED') === !!data.sharedMembership;
      const label = preview ? (plan.available ? '购买预览' : '当前不可购买') : existing ? '继续付款' :
        online ? (sameType ? '支付宝续费' : '支付宝支付') : manual ? '人工付款' : '';
      const duration = plan.durationMonths ? plan.durationMonths + ' 个月' : plan.durationDays + ' 天';
      const terms = plan.type === 'VIP'
        ? [duration, (plan.membershipType || 'VIP'), '等级 ' + (plan.membershipLevel || 1),
          data.sharedMembership ? '通用会员' : 'APP 专属会员'].join(' · ')
        : plan.points + ' 点 · ' + data.pointValidityDays + ' 天有效 · ' +
          (data.independentPointWallet ? '仅当前 APP 可用' : '账号共享');
      article.append(node('h3', plan.name), price, node('p', terms));
      if (sameType) article.append(node('p', '本次续费在当前到期日后叠加。'));
      if (plan.benefits) article.append(node('p', plan.benefits));
      const actions = node('div', '');
      actions.className = 'plan-actions';
      if (label) {
        const button = purchaseButton(label, preview);
        button.addEventListener('click', () => existing
          ? resumePayment(existing.orderNo, button)
          : mode ? submit(plan.id, mode, button) : showManualPayment(plan, button));
        actions.append(button);
      }
      if (!preview && online && manual && !existing) {
        const manualButton = purchaseButton('人工付款', false);
        manualButton.className = 'secondary';
        manualButton.addEventListener('click', () => showManualPayment(plan, manualButton));
        actions.append(manualButton);
      }
      if (actions.childElementCount) article.append(actions);
      grid.append(article);
    }
    byId('plans').append(section);
  }
  const nav = byId('shop-nav');
  nav.replaceChildren();
  for (const [type, id] of sections) {
    const link = node('a', type === 'VIP' ? '会员套餐' : 'AI 点数');
    link.href = '#' + id;
    nav.append(link);
  }
  if (!preview) {
    const historyLink = node('a', '购买记录');
    historyLink.href = '#history';
    nav.append(historyLink);
  }
  nav.hidden = !nav.childElementCount;
}

function purchaseButton(label, disabled) {
  const button = node('button', label);
  button.type = 'button';
  button.disabled = disabled;
  return button;
}

function focusOrder() {
  byId('order-title').focus({preventScroll: true});
  byId('order').scrollIntoView({block: 'start'});
}

function setSupportLink(id) {
  const link = byId(id);
  link.hidden = true;
  try {
    const url = new URL(storefront?.supportUrl);
    if (url.protocol !== 'https:') return;
    link.href = url.href;
    link.hidden = false;
  } catch (error) {
    link.removeAttribute('href');
  }
}

function showManualPayment(plan, button) {
  if (busy) return;
  const dialog = byId('manual-dialog');
  byId('manual-summary').textContent = plan.name + ' · ' + money(plan.priceCents);
  byId('manual-dialog-instructions').textContent = storefront.manualPaymentInstructions;
  setSupportLink('manual-support');
  dialog.querySelector('form').onsubmit = event => {
    if (event.submitter?.value !== 'confirm') return;
    event.preventDefault();
    dialog.close();
    submit(plan.id, null, button);
  };
  dialog.showModal();

}

function displayDate(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : '';
}

function orderStatus(data) {
  const labels = {PENDING: '待人工确认付款', PAID: '已到账', CANCELLED: '订单已关闭',
    FAILED: '支付失败', REFUNDED: '已退款', PARTIAL_REFUNDED: '部分退款'};
  if (data.payStatus === 'PENDING' && data.expired && data.payChannel === 'ALIPAY') return '支付时限已结束';
  return data.payStatus === 'PENDING' && data.payChannel === 'ALIPAY'
    ? '待支付' : labels[data.payStatus] || data.payStatus;
}

function orderEntitlement(data) {
  if (data.points != null) return pointAmount.format(data.points) + ' 点';
  const duration = data.durationMonths ? data.durationMonths + ' 个月' :
    data.membershipDurationDays ? data.membershipDurationDays + ' 天' : '';
  const membership = !data.membershipType || data.membershipType === 'vip' ? 'VIP' : data.membershipType;
  return [duration, membership, data.membershipLevel ? '等级 ' + data.membershipLevel : ''].filter(Boolean).join(' · ');
}

function renderOrderDetails(data) {
  const details = byId('order-details');
  details.replaceChildren();
  function show(label, value) {
    if (value == null || value === '') return;
    const field = document.createElement('div');
    field.append(node('dt', label), node('dd', value));
    details.append(field);
  }
  show('套餐', data.shopPlanName);
  show('购买权益', orderEntitlement(data));
  show(data.paidAt ? '实付金额' : '订单金额', money(data.amountCents));
  show('付款方式', data.payChannel === 'ALIPAY' ? '支付宝' : data.payChannel === 'OTHER' ? '人工付款' : data.payChannel);
  show('下单时间', displayDate(data.createdAt));
  show('支付时间', displayDate(data.paidAt));
  if (data.payStatus === 'PENDING' && data.payChannel === 'ALIPAY') show('付款截止', displayDate(data.expireAt));
  if (data.refundedAmountCents > 0) show('已退金额', money(data.refundedAmountCents));
  if (data.pointBatch) {
    show('本批次剩余', pointAmount.format(data.pointBatch.remainingPoints) + ' 点');
    const expiresAt = displayDate(data.pointBatch.expiresAt);
    show('点数到期', expiresAt + (data.pointBatch.expired ? '（已到期）' : ''));
  }
}

function showOrder(data) {
  if (order?.orderNo !== data.orderNo) byId('copy-order').textContent = '复制订单号';
  if (order && order.orderNo !== data.orderNo) {
    pollUntil = 0;
    delete savedSession.pollUntil;
    clearTimeout(pollTimer);
  }
  order = data;
  savedSession.orderNo = data.orderNo;
  saveSession();
  byId('order').hidden = false;
  const awaitingResult = data.payStatus === 'PENDING' && !data.expired && pollUntil > 0;
  const statusText = awaitingResult && Date.now() >= pollUntil ? '付款结果待确认' :
    awaitingResult ? '正在确认到账' : orderStatus(data);
  byId('order-state').textContent = statusText;
  renderOrderDetails(data);
  byId('order-number').textContent = '订单号 ' + data.orderNo;
  setSupportLink('order-support');
  byId('order-manual-link').hidden = !(data.payStatus === 'PENDING' && data.payChannel === 'OTHER' && storefront?.manualPaymentInstructions);
  const result = byId('order-result');
  let message = '';
  if (data.payStatus === 'PAID') {
    if (data.points != null) message = '本次到账 ' + data.points + ' 点';
    else {
      const member = storefront?.membership;
      const duration = data.durationMonths ? data.durationMonths + ' 个月' :
        data.membershipDurationDays ? data.membershipDurationDays + ' 天' : '';
      message = duration ? '本次到账 ' + duration + '会员' : '会员权益已到账';
      if (member?.active && member.expireAt) message += '。当前会员到期时间 ' + displayDate(member.expireAt);
    }
  } else if (data.payStatus === 'PENDING' && data.payChannel === 'OTHER') {
    message = storefront?.manualPaymentInstructions ? '按人工付款指引完成付款，联系时请附上订单号。' : '请联系 APP 客服确认付款。';
  } else if (awaitingResult || data.expired || data.payStatus === 'CANCELLED') {
    message = '如果已经付款，请刷新状态或复制订单号联系客服。';
  }
  result.textContent = message;
  result.hidden = !message;
}

function showCheckout(checkout) {
  showOrder(checkout.order);
  const link = byId('pay-link');
  link.hidden = true;
  link.removeAttribute('href');
  const paymentUrl = checkout.paymentParams?.browserUrl;
  if (!paymentUrl) return;
  const url = new URL(paymentUrl);
  if (url.protocol !== 'https:') throw new Error('支付地址无效');
  link.href = url.href;
  link.hidden = false;
}

function orderPath(orderNo) {
  return '/orders/' + encodeURIComponent(orderNo);
}

async function restoreOrder(orderNo, reveal) {
  if (busy) return;
  busy = true;
  try {
    const status = await request(orderPath(orderNo));
    if (status.canResume && ['PAGE', 'WAP'].includes(status.payMode)) {
      showCheckout(await request(orderPath(orderNo) + '/payment'));
    } else {
      byId('pay-link').hidden = true;
      showOrder(status);
    }
    if (reveal) focusOrder();
  } catch (error) {
    const feedback = byId(reveal ? 'history-status' : 'status');
    feedback.textContent = error.message;
    if (reveal) feedback.scrollIntoView({block: 'nearest'});
  } finally {
    busy = false;
    scheduleOrderCheck();
  }
}

function scheduleOrderCheck() {
  clearTimeout(pollTimer);
  if (!document.hidden && Date.now() < pollUntil && order?.payStatus === 'PENDING' && !order.expired) {
    pollTimer = setTimeout(() => refreshOrder(true), 5000);
  }
}

async function refreshOrder(automatic) {
  if (!order || busy || refreshingOrder) {
    if (automatic) scheduleOrderCheck();
    return;
  }
  const orderNo = order.orderNo;
  const previousStatus = order.payStatus;
  refreshingOrder = true;
  const button = byId('refresh');
  button.disabled = true;
  try {
    const status = await request(orderPath(orderNo));
    if (order?.orderNo !== orderNo) return;
    showOrder(status);
    if (!status.canResume) byId('pay-link').hidden = true;
    if (status.payStatus === 'PAID' && (!automatic || previousStatus !== 'PAID')) {
      pollUntil = 0;
      delete savedSession.pollUntil;
      saveSession();
      await load();
      showOrder(status);
    }
    if (!automatic || previousStatus !== status.payStatus) await loadHistory();
  } catch (error) {
    if (!automatic) byId('status').textContent = error.message;
  } finally {
    refreshingOrder = false;
    button.disabled = false;
    scheduleOrderCheck();
  }
}

async function loadHistory(page = historyPage) {
  const revision = ++historyRevision;
  historyPage = page;
  const type = byId('history-type').value;
  const status = byId('history-state').value;
  const filtered = !!(type || status);
  const query = new URLSearchParams({page, size: 10});
  if (type) query.set('type', type);
  if (status) query.set('status', status);
  byId('history').hidden = false;
  byId('history-reset').hidden = !filtered;
  byId('history-retry').hidden = true;
  byId('history-status').textContent = '正在读取购买记录…';
  byId('history-prev').disabled = byId('history-next').disabled = true;
  try {
    const data = await request('/orders?' + query);
    if (revision !== historyRevision) return;
    const lastPage = Math.max(0, data.totalPages - 1);
    if (page > lastPage) return loadHistory(lastPage);
    historyPage = data.number;
    byId('history-list').replaceChildren();
    for (const item of data.content) {
      const row = document.createElement('li');
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'history-order';
      button.append(node('strong', item.shopPlanName || orderEntitlement(item)),
        node('span', orderStatus(item) + ' · ' + money(item.amountCents)),
        node('small', [displayDate(item.createdAt), item.orderNo].filter(Boolean).join(' · ')));
      button.addEventListener('click', async () => {
        button.disabled = true;
        try { await restoreOrder(item.orderNo, true); }
        finally { button.disabled = false; }
      });
      row.append(button);
      byId('history-list').append(row);
    }
    byId('history-status').textContent = data.content.length ? '' : (filtered ? '没有符合条件的订单' : '暂无购买记录');
    byId('history-pages').hidden = data.totalPages <= 1;
    byId('history-page').textContent = (historyPage + 1) + ' / ' + data.totalPages;
    byId('history-prev').disabled = data.first;
    byId('history-next').disabled = data.last;
  } catch (error) {
    if (revision !== historyRevision) return;
    byId('history-status').textContent = error.code ? error.message : '暂时无法读取购买记录，请重试。';
    byId('history-retry').hidden = error.code === 1501;
  }
}

function applyHistoryFilters() {
  byId('history-list').replaceChildren();
  byId('history-pages').hidden = true;
  loadHistory(0);
}

function beginPayment() {
  if (byId('pay-link').hidden) return false;
  pollUntil = Date.now() + 120000;
  savedSession.pollUntil = pollUntil;
  saveSession();
  showOrder(order);
  scheduleOrderCheck();
  return true;
}

async function resumePayment(orderNo, button) {
  if (busy) return;
  busy = true;
  const label = button.textContent;
  button.disabled = true;
  button.textContent = '正在打开支付宝…';
  try {
    showCheckout(await request(orderPath(orderNo) + '/payment'));
    focusOrder();
    if (beginPayment()) window.location.assign(byId('pay-link').href);
    else await load();
  } catch (error) {
    byId('status').textContent = error.message;
    byId('status').scrollIntoView({block: 'nearest'});
  } finally {
    busy = false;
    button.disabled = false;
    button.textContent = label;
  }
}

async function submit(planId, mode, button) {
  if (busy) return;
  busy = true;
  const label = button.textContent;
  button.disabled = true;
  button.textContent = '正在创建订单…';
  try {
    const operation = (mode || 'manual') + ':' + planId;
    if (!pendingRequests.has(operation)) {
      const bytes = crypto.getRandomValues(new Uint8Array(16));
      pendingRequests.set(operation, Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join(''));
      savePendingRequests();
    }
    const key = pendingRequests.get(operation);
    byId('pay-link').hidden = true;
    byId('status').textContent = '';
    if (!mode) {
      showOrder(await request('/orders', {planId}, key));
    } else {
      showCheckout(await request('/checkout', {planId, payChannel: 'ALIPAY', payMode: mode}, key));
    }
    pendingRequests.delete(operation);
    savePendingRequests();
    focusOrder();
    if (mode && beginPayment()) {
      window.location.assign(byId('pay-link').href);
      return;
    }
    if (order.payStatus === 'PAID') {
      await load();
      showOrder(order);
    }
    await loadHistory(0);
  } catch (error) {
    byId('status').textContent = error.message;
    byId('status').scrollIntoView({block: 'nearest'});
  } finally {
    busy = false;
    button.disabled = false;
    button.textContent = label;
  }
}

byId('refresh').addEventListener('click', () => refreshOrder(false));
byId('pay-link').addEventListener('click', beginPayment);
byId('copy-order').addEventListener('click', async () => {
  if (!order) return;
  try {
    await navigator.clipboard.writeText(order.orderNo);
    byId('copy-order').textContent = '已复制';
  } catch (error) {
    const selection = window.getSelection();
    const range = document.createRange();
    range.selectNodeContents(byId('order-number'));
    selection.removeAllRanges();
    selection.addRange(range);
  }
});
window.addEventListener('pageshow', event => {
  if (event.persisted) refreshOrder(true);
});
document.addEventListener('visibilitychange', () => {
  if (document.hidden) clearTimeout(pollTimer);
  else if (order?.payStatus === 'PENDING' || order?.payStatus === 'CANCELLED') refreshOrder(true);
});

byId('history-type').addEventListener('change', applyHistoryFilters);
byId('history-state').addEventListener('change', applyHistoryFilters);
byId('history-reset').addEventListener('click', () => {
  byId('history-type').value = '';
  byId('history-state').value = '';
  byId('history-type').focus();
  applyHistoryFilters();
});
byId('history-retry').addEventListener('click', () => loadHistory());
byId('history-prev').addEventListener('click', () => loadHistory(historyPage - 1));
byId('history-next').addEventListener('click', () => loadHistory(historyPage + 1));
load().then(async () => {
  if (preview) return;
  await loadHistory();
  if (savedSession.orderNo) await restoreOrder(savedSession.orderNo, !!savedSession.pollUntil);
})
  .catch(error => { byId('status').textContent = error.message; });
