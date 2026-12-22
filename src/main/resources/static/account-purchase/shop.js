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
let token = savedSession.token || '';
const money = cents => '¥' + (cents / 100).toFixed(2);
const pointAmount = new Intl.NumberFormat('zh-CN', {maximumFractionDigits: 6});
const catalogPrice = new Intl.NumberFormat('zh-CN', {maximumFractionDigits: 2});
const catalogMoney = cents => '¥' + catalogPrice.format(cents / 100);
let order;
let busy = false;
let copyTimer;
let historyPage = 0;
let historyRevision = 0;
let pollTimer;
let pollUntil = Number(savedSession.pollUntil) || 0;
let refreshingOrder = false;
let storefront;
const pendingRequests = new Map(Object.entries(savedSession.pendingRequests || {}));
const pendingOrderMessage = '此方案已有待处理订单，请先处理原订单。';
const activeOrders = data => data?.activeOrders ?? data?.pendingBrowserOrders ?? [];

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
  query.delete('productId');
  query.set('storefront', 'true');
  const response = await fetch('/admin/account-purchase/preview?' + query, {
    cache: 'no-store',
    headers: {Authorization: 'Bearer ' + (localStorage.getItem('lph_token') || '')}
  });
  const result = await response.json();
  if (!response.ok || result.code !== 0) throw new Error(result.message || '无法读取商城预览，请重新登录后台。');
  return result.data;
}

async function request(path = '', body, key) {
  if (!token) throw new Error('购买会话已过期，请从 APP 重新打开。');
  const headers = {'X-Purchase-Session': token, 'Content-Type': 'application/json'};
  if (key) headers['Idempotency-Key'] = key;
  const response = await fetch('/public/account-purchase' + path, {
    method: body ? 'POST' : 'GET',
    cache: 'no-store',
    headers,
    body: body ? JSON.stringify(body) : undefined
  });
  const result = await response.json();
  if (!token) throw new Error('购买会话已过期，请从 APP 重新打开。');
  if (!response.ok || result.code !== 0) {
    if (result.code === 1501) {
      expireSession();
    }
    const error = new Error(result.message || '请求失败');
    error.code = result.code;
    throw error;
  }
  return result.data;
}

function showCatalogNotice(title, message, orderNo, canRetry = false) {
  byId('status').textContent = '';
  byId('catalog-notice-title').textContent = title;
  byId('catalog-notice-message').textContent = message;
  byId('catalog-notice-order').textContent = orderNo ? '订单号 ' + orderNo : '';
  byId('catalog-notice-order').hidden = !orderNo;
  byId('catalog-retry').hidden = !canRetry;
  byId('catalog-notice').hidden = false;
}

function expireSession() {
  const orderNo = savedSession.orderNo;
  token = '';
  clearTimeout(pollTimer);
  pollUntil = 0;
  savedSession = {};
  saveSession();
  byId('status').hidden = true;
  byId('plans').replaceChildren();
  for (const id of ['manual-dialog', 'simulation-dialog']) byId(id).close();
  for (const id of ['account', 'order', 'shop-nav', 'manual-payment', 'history', 'pay-link']) byId(id).hidden = true;
  showCatalogNotice('购买会话已过期', '请回到 APP，重新打开购买页。', orderNo);
  byId('catalog-notice-title').focus();
}

function node(tag, value) {
  const element = document.createElement(tag);
  element.textContent = value;
  return element;
}

async function load() {
  if (!preview && !/^[a-f0-9]{64}$/.test(token)) {
    showCatalogNotice('请从 APP 打开购买页', '在 APP 中进入会员与 AI 点数页面，即可查看账号权益和可购买套餐。');
    return;
  }
  const data = preview ? await previewCatalog() : await request();
  byId('catalog-notice').hidden = true;
  byId('catalog-skeleton').hidden = true;
  const firstLoad = !storefront;
  storefront = data;
  byId('preview-note').hidden = !preview;
  const title = byId('title');
  title.textContent = data.appName || '懒一夕';
  title.hidden = false;
  document.title = data.appName ? data.appName + ' · 懒一夕' : '懒一夕';
  byId('subtitle').textContent = data.subtitle || '';
  byId('subtitle').hidden = !data.subtitle;
  if (!preview) {
    const member = data.membership;
    const name = member.permanent ? '永久授权' : !member.membershipType || member.membershipType === 'vip' ? 'VIP' : member.membershipType;
    byId('membership').textContent = member.active
      ? name
      : member.expireAt ? '当前无有效会员' : '未开通';
    if (member.expireAt && !member.permanent) byId('membership').append(node('small', '到期时间 ' + displayDate(member.expireAt)));
    byId('balance').textContent = data.balancePoints == null ? '—' : pointAmount.format(data.balancePoints);
    byId('account').hidden = false;
  }
  const online = (data.onlinePaymentChannels || []).includes('ALIPAY');
  const manual = !!data.manualPaymentInstructions;
  const supportsWap = (data.browserPaymentModes || []).includes('WAP');
  const mode = online ? (supportsWap && /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent) ? 'WAP' : 'PAGE') : null;
  byId('manual-payment').hidden = !manual;
  byId('manual-instructions').textContent = data.manualPaymentInstructions || '';
  byId('status').textContent = !preview && !online && !manual ? '当前暂无可用的付款方式。' : '';
  const catalog = byId('plans');
  catalog.replaceChildren();
  const pending = new Map();
  for (const item of activeOrders(data)) {
    if (item.payStatus === 'PENDING' && !item.expired && !pending.has(item.planId)) pending.set(item.planId, item);
  }
  const sections = [];
  const namedAnchors = new Set();
  const categoryNames = {VIP: '订阅会员', PERMANENT_ACCESS: '永久授权', AI_CREDITS: 'AI 点数'};
  const categoryAnchors = {VIP: 'membership-plans', PERMANENT_ACCESS: 'permanent-plans', AI_CREDITS: 'points-plans'};
  const products = new Map();
  for (const plan of data.plans) {
    const key = plan.productId ?? plan.type;
    if (!products.has(key)) products.set(key, []);
    products.get(key).push(plan);
  }
  const groups = new Map();
  for (const plans of products.values()) {
    const product = plans[0];
    const name = product.displayGroup?.trim() || categoryNames[product.type] || '商品';
    if (!groups.has(name)) groups.set(name, []);
    groups.get(name).push(plans);
  }
  let standaloneProducts;
  let planIndex = 0;
  for (const groupedProducts of groups.values()) {
    const useGroupLayout = groupedProducts.length > 1;
    let mount = catalog;
    if (useGroupLayout) {
      standaloneProducts = null;
      mount = node('div', '');
      mount.className = 'catalog-group';
      catalog.append(mount);
    }
    for (const plans of groupedProducts) {
      const product = plans[0];
      const singlePlan = plans.length === 1;
      const productBenefits = product.productBenefits?.trim() ? product.productBenefits : '';
      const benefitsLabel = product.type === 'VIP' ? '会员权益' : '商品权益';
      const section = document.createElement('section');
      section.className = 'product-group';
      const introduction = node('div', '');
      introduction.className = 'product-intro';
      const productCopy = node('div', '');
      productCopy.className = 'product-copy';
      const grid = document.createElement('div');
      grid.className = 'plans';
      if (!singlePlan) {
        const benefitLines = plans.map(plan => (plan.benefits?.trim() || '').split(/\r?\n/).reduce(
          (total, line) => total + Math.max(1, Math.ceil(line.length / 22)), 0));
        const longest = Math.max(...benefitLines);
        if (longest >= 9 && longest - Math.min(...benefitLines) >= 6) grid.classList.add('plans-with-long-benefits');
      }
      const anchor = categoryAnchors[product.type];
      section.id = anchor && !namedAnchors.has(anchor) ? anchor : 'catalog-product-' + sections.length;
      if (anchor) namedAnchors.add(anchor);
      const productName = product.productName || categoryNames[product.type] || '商品';
      sections.push({name: productName, id: section.id});
      const productTitle = node('h2', productName);
      productTitle.className = 'product-title';
      introduction.append(productTitle);
      if (product.productDescription) productCopy.append(node('p', product.productDescription));
      if (!singlePlan && productBenefits) {
        const sharedBenefits = node('div', '');
        sharedBenefits.className = 'product-benefits';
        const body = node('p', productBenefits);
        const parts = productBenefits.split(/(\r?\n(?:[ \t]*\r?\n)+)/);
        const paragraphs = parts.filter((part, index) => index % 2 === 0);
        if (paragraphs.length === 2 && paragraphs.every(text => text.trim() && text.length <= 84)) {
          body.className = 'product-benefits-columns';
          const separator = node('span', parts[1]);
          separator.className = 'benefit-paragraph-break';
          body.replaceChildren(node('span', paragraphs[0]), separator, node('span', paragraphs[1]));
        }
        const label = node('h3', benefitsLabel);
        label.className = 'benefits-label';
        sharedBenefits.append(label, body);
        productCopy.append(sharedBenefits);
      }
      if (productCopy.childElementCount) introduction.append(productCopy);
      section.append(introduction, grid);
      for (const plan of plans) {
        const article = document.createElement('article');
        article.id = 'plan-' + plan.id;
        article.tabIndex = -1;
        if (firstLoad && planIndex < 6) {
          article.style.setProperty('--entrance-delay', 140 + planIndex * 55 + 'ms');
          planIndex++;
        }
        const existing = pending.get(plan.id);
        const member = data.membership;
        const permanent = plan.type === 'PERMANENT_ACCESS';
        const pointsPlan = plan.type === 'AI_CREDITS';
        const sameType = (plan.type === 'VIP' || permanent) && member?.active &&
          (member.membershipType || 'vip') === (plan.membershipType || 'vip') &&
          (permanent || (member.membershipLevel || 1) === (plan.membershipLevel || 1)) &&
          (member.scope === 'SHARED') === !!data.sharedMembership;
        const alreadyOwned = permanent && sameType && member.permanent;
        const unavailable = !plan.available || (!preview && !online && !manual);
        const checkingPayment = existing && pollUntil > 0 && savedSession.orderNo === existing.orderNo;
        const label = existing ? (checkingPayment ? '查看结果' : '查看订单') :
          alreadyOwned ? '已拥有' : unavailable ? '暂不可购买' :
          preview ? '预览购买' : sameType ? '续费' : '购买';
        const duration = pointsPlan ? pointValidityLabel(plan, data.pointValidityDays) :
          permanent ? '永久有效' : membershipDuration(plan.durationMonths, plan.durationDays);
        const quantityName = pointsPlan && /^([\d,]+)\s*(?:P|点(?:数)?)?$/i.exec(plan.name.trim());
        const quantityIsName = quantityName && Number(quantityName[1].replace(/,/g, '')) === plan.points;
        const heading = node('h3', plan.name);
        heading.className = 'plan-title';
        const details = node('div', '');
        details.className = 'plan-details';
        if (pointsPlan) {
          const quantity = quantityIsName ? heading : node('p', '');
          quantity.classList.add('plan-point-quantity');
          quantity.replaceChildren(node('span', pointAmount.format(plan.points)), node('small', 'P'));
          details.append(quantity);
          if (!quantityIsName) details.append(heading);
        } else {
          details.append(heading);
        }
        if (duration) {
          const validity = node('p', duration);
          validity.className = 'plan-validity';
          details.append(validity);
        }
        if (plan.badgeText?.trim()) {
          const badge = node('small', plan.badgeText);
          badge.className = 'plan-badge';
          heading.append(badge);
        }
        if (sameType && !permanent) details.append(node('p', '本次续费在当前到期日后叠加。'));
        const limits = [
          plan.productPurchaseLimit ? '商品限购 ' + plan.productPurchaseLimit + ' 次' : '',
          plan.purchaseLimit ? '此方案限购 ' + plan.purchaseLimit + ' 次' : ''
        ].filter(Boolean);
        if (limits.length) details.append(node('p', limits.join(' · ')));
        const button = planPurchaseButton(plan, existing, label, !existing && (unavailable || alreadyOwned));
        if (!existing && !button.disabled && (preview || manual)) button.setAttribute('aria-haspopup', 'dialog');
        if (existing) button.addEventListener('click', () => restoreOrder(existing.orderNo, true, pendingOrderMessage));
        else if (preview) button.addEventListener('click', () => showSimulatedOrder(plan));
        else if (mode && manual) button.addEventListener('click', () => choosePayment(plan, mode, button));
        else button.addEventListener('click', () => mode ? submit(plan.id, mode, button) : showManualPayment(plan, button));
        article.append(details);
        if (singlePlan) {
          const paragraphs = [productBenefits, plan.benefits].filter(text => text?.trim());
          if (paragraphs.length) {
            const benefits = node('div', '');
            benefits.className = 'plan-benefits';
            const label = node('h4', benefitsLabel);
            label.className = 'benefits-label';
            benefits.append(label);
            for (const text of new Set(paragraphs)) benefits.append(node('p', text));
            article.append(benefits);
          }
        } else if (plan.benefits?.trim()) {
          const benefits = node('p', plan.benefits);
          benefits.className = 'plan-benefits';
          article.append(benefits);
        }
        article.append(button);
        grid.append(article);
      }
      if (singlePlan) {
        if (!standaloneProducts) {
          standaloneProducts = document.createElement('div');
          standaloneProducts.className = 'standalone-products';
          mount.append(standaloneProducts);
        }
        standaloneProducts.append(section);
      } else {
        standaloneProducts = null;
        mount.append(section);
      }
    }
    if (useGroupLayout) standaloneProducts = null;
  }
  const nav = byId('shop-nav');
  nav.replaceChildren();
  const tabs = node('div', '');
  tabs.className = 'shop-tabs';
  const productLinks = node('div', '');
  productLinks.className = 'shop-product-links';
  productLinks.addEventListener('scroll', () => updateProductNavOverflow(productLinks), {passive: true});
  for (const {name, id} of sections) {
    const link = node('a', name);
    link.href = '#' + id;
    productLinks.append(link);
  }
  if (sections.length) {
    tabs.append(productLinks);
    nav.append(tabs);
  }
  if (!preview) {
    const historyLink = node('a', '购买记录');
    historyLink.className = 'shop-history-link';
    historyLink.href = '#history';
    nav.append(historyLink);
  }
  nav.hidden = preview && sections.length === 0;
  updateShopNav();
  if (!catalog.querySelector('button:not(:disabled)')) {
    showCatalogNotice('当前没有可购买的套餐', preview ? '此预览暂无可用的购买方案。' : '可返回 APP 查看账号权益，或在下方查看购买记录。', null, !preview);
  }
  return data;
}

function purchaseButton(label, disabled) {
  const button = node('button', label);
  button.type = 'button';
  button.disabled = disabled;
  return button;
}

function planPurchaseButton(plan, existing, label, disabled) {
  const button = purchaseButton('', disabled);
  button.className = 'plan-purchase';
  const priceCents = existing?.amountCents ?? plan.priceCents;
  const originalCents = existing ? existing.originalPriceCents : plan.originalPriceCents;
  const price = node('span', '');
  price.className = 'plan-price';
  const amount = node('span', catalogMoney(priceCents));
  amount.className = 'plan-price-amount';
  price.append(amount);
  const original = originalCents > priceCents ? node('del', catalogMoney(originalCents)) : null;
  if (original) price.append(original);
  price.style.setProperty('--price-length', amount.textContent.length + (original ? original.textContent.length * .65 : 0));
  const action = node('span', disabled ? label : '');
  action.className = 'plan-purchase-label';
  action.setAttribute('aria-hidden', 'true');
  button.append(price, action);
  button.setAttribute('aria-label', [label, plan.name, amount.textContent, original && '原价 ' + original.textContent]
    .filter(Boolean).join('，'));
  return button;
}

function setButtonLoading(button, loading) {
  button.disabled = loading;
  if (loading) button.setAttribute('aria-busy', 'true');
  else button.removeAttribute('aria-busy');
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

function choosePayment(plan, mode, button) {
  if (busy) return;
  const dialog = byId('payment-method-dialog');
  byId('payment-method-summary').textContent = plan.name + ' · ' + catalogMoney(plan.priceCents);
  dialog.querySelector('form').onsubmit = event => {
    const method = event.submitter?.value;
    if (method !== 'alipay' && method !== 'manual') return;
    event.preventDefault();
    dialog.close();
    if (method === 'alipay') submit(plan.id, mode, button);
    else showManualPayment(plan, button);
  };
  dialog.showModal();
}

function showManualPayment(plan, button) {
  if (busy) return;
  if (order?.planId === plan.id && order.payStatus === 'PENDING' && !order.expired) {
    restoreOrder(order.orderNo, true, pendingOrderMessage);
    return;
  }
  const dialog = byId('manual-dialog');
  const terms = plan.type === 'AI_CREDITS' ? pointAmount.format(plan.points) + ' 点 · ' + pointValidityLabel(plan, storefront.pointValidityDays) :
    plan.type === 'PERMANENT_ACCESS' ? '永久有效' : membershipDuration(plan.durationMonths, plan.durationDays);
  byId('manual-summary').textContent = [plan.name, catalogMoney(plan.priceCents), terms].filter(Boolean).join(' · ');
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

function showSimulatedOrder(plan) {
  if (busy) return;
  const dialog = byId('simulation-dialog');
  const result = byId('simulation-result');
  const confirm = byId('simulation-confirm');
  const close = byId('simulation-close');
  byId('simulation-summary').textContent = plan.name + ' · 展示金额 ' + catalogMoney(plan.priceCents);
  byId('simulation-note').textContent = '当前为购买预览，仅演示下单流程。';
  result.hidden = true;
  confirm.hidden = false;
  close.textContent = '取消';
  dialog.querySelector('form').onsubmit = event => {
    if (event.submitter !== confirm) return;
    event.preventDefault();
    result.textContent = '模拟下单完成。实际支付 ¥0.00。';
    result.hidden = false;
    confirm.hidden = true;
    close.textContent = '完成';
    close.focus();
  };
  dialog.showModal();
}

function displayDate(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : '';
}

function membershipDuration(months, days) {
  return [months > 0 ? months + ' 个月' : '', days > 0 ? days + ' 天' : ''].filter(Boolean).join(' ');
}

function pointValidityLabel(data, appDays) {
  const unit = data.pointValidityUnit;
  const units = {YEAR: '年', MONTH: '个月', WEEK: '周', DAY: '天', HOUR: '小时'};
  if (unit === 'PERMANENT') return '永久有效';
  if (units[unit]) return data.pointValidityAmount + units[unit];
  return appDays == null ? '' : appDays + '天';
}

function orderState(data) {
  if (data.payStatus === 'PENDING' && data.manualPaymentReportedAt) return 'REVIEW';
  if (data.payStatus === 'PENDING' && data.expired) return 'EXPIRED';
  if (data.payStatus === 'CANCELLED') return data.closureStatus || 'CLOSED';
  return data.payStatus;
}

function orderStatus(state) {
  const labels = {PENDING: '未支付', REVIEW: '待核对', CONFIRMING: '确认中', PAID: '已到账',
    EXPIRED: '已过期', CANCELLED: '已取消', CLOSED: '已关闭',
    FAILED: '支付失败', REFUNDED: '已退款', PARTIAL_REFUNDED: '部分退款'};
  return labels[state] || state;
}

function orderEntitlement(data) {
  if (data.points != null) return pointAmount.format(data.points) + ' 点';
  if (data.permanentMembership) return '永久授权';
  const duration = membershipDuration(data.durationMonths, data.membershipDurationDays);
  const membership = !data.membershipType || data.membershipType === 'vip' ? 'VIP' : data.membershipType;
  return [duration, membership].filter(Boolean).join(' · ');
}

function renderOrderDetails(data, details = byId('order-details')) {
  details.replaceChildren();
  function show(label, value) {
    if (value == null || value === '') return;
    const field = document.createElement('div');
    field.append(node('dt', label), node('dd', value));
    details.append(field);
  }
  show('套餐', data.shopPlanName);
  show('购买权益', orderEntitlement(data));
  if (data.points != null) show('点数有效期', pointValidityLabel(data));
  show(data.paidAt ? '实付金额' : '订单金额', money(data.amountCents));
  show('付款方式', data.payChannel === 'ALIPAY' ? '支付宝' : data.payChannel === 'OTHER' ? '人工付款' : data.payChannel);
  show('下单时间', displayDate(data.createdAt));
  show('支付时间', displayDate(data.paidAt));
  if (data.payStatus === 'PENDING' && !data.manualPaymentReportedAt) show('付款截止', displayDate(data.expireAt));
  if (data.manualPaymentReportedAt) show('提交付款时间', displayDate(data.manualPaymentReportedAt));
  if (data.refundedAmountCents > 0) show('已退金额', money(data.refundedAmountCents));
  if (data.pointBatch) {
    show('本批次剩余', pointAmount.format(data.pointBatch.remainingPoints) + ' 点');
    const expiresAt = displayDate(data.pointBatch.expiresAt);
    show('点数到期', expiresAt ? expiresAt + (data.pointBatch.expired ? '（已到期）' : '') : '永久有效');
  }
}

function showOrder(data) {
  if (order?.orderNo !== data.orderNo) {
    resetCopyFeedback();
    byId('pending-order-note').hidden = true;
  }
  if ((order && order.orderNo !== data.orderNo) || (pollUntil > 0 && (data.payStatus !== 'PENDING' || data.expired))) {
    pollUntil = 0;
    delete savedSession.pollUntil;
    clearTimeout(pollTimer);
  }
  order = data;
  savedSession.orderNo = data.orderNo;
  saveSession();
  byId('order').hidden = false;
  const awaitingResult = data.payStatus === 'PENDING' && !data.expired && pollUntil > 0;
  const confirmationTimedOut = awaitingResult && Date.now() >= pollUntil;
  const state = awaitingResult ? 'CONFIRMING' : orderState(data);
  byId('order-state').textContent = confirmationTimedOut ? '待确认' : orderStatus(state);
  byId('order-state').dataset.state = state;
  renderOrderDetails(data);
  byId('order-number').textContent = '订单号 ' + data.orderNo;
  if (awaitingResult) byId('pay-link').hidden = true;
  const repurchase = byId('order-repurchase');
  const closed = data.payStatus === 'CANCELLED' || (data.payStatus === 'PENDING' && data.expired && !data.manualPaymentReportedAt);
  const plan = closed ? byId('plan-' + data.planId) : null;
  repurchase.hidden = !plan?.querySelector('button:not(:disabled)');
  if (!repurchase.hidden) repurchase.href = '#' + plan.id;
  setSupportLink('order-support');
  const awaitingManualPayment = data.manualShopOrder && data.payStatus === 'PENDING' &&
    !data.expired && !data.manualPaymentReportedAt;
  byId('order-manual-link').hidden = !(awaitingManualPayment && storefront?.manualPaymentInstructions);
  byId('report-payment').hidden = !awaitingManualPayment;
  byId('cancel-order').hidden = !awaitingManualPayment;
  if (data.payStatus !== 'PENDING' || data.expired) byId('pending-order-note').hidden = true;
  const result = byId('order-result');
  let message = '';
  if (data.payStatus === 'PAID') {
    if (data.points != null) message = '本次到账 ' + pointAmount.format(data.points) + ' 点';
    else if (data.permanentMembership) message = '永久授权已生效';
    else {
      const member = storefront?.membership;
      const duration = membershipDuration(data.durationMonths, data.membershipDurationDays);
      message = duration ? '本次到账 ' + duration + '会员' : '会员权益已到账';
      if (member?.active && member.expireAt && !member.permanent) message += '。当前会员到期时间 ' + displayDate(member.expireAt);
    }
  } else if (data.payStatus === 'PENDING' && data.manualPaymentReportedAt) {
    message = '已提交付款通知，请等待核对。核对后权益将到账。';
  } else if (awaitingManualPayment) {
    message = '按付款指引完成付款后，点击「我已付款」。联系时请附上订单号。';
  } else if (awaitingResult) {
    message = confirmationTimedOut ? '若已付款，可刷新状态，或通过购买记录回查。' : '正在核实支付状态，无需重复支付。';
  } else if (data.payStatus === 'PENDING' && !data.expired && data.payMode && !['PAGE', 'WAP'].includes(data.payMode)) {
    message = '这笔订单从 APP 发起，请在 APP 内继续付款。';
  } else if (data.expired || data.payStatus === 'CANCELLED') {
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
  link.hidden = byId('order-state').dataset.state === 'CONFIRMING';
}

function orderPath(orderNo) {
  return '/orders/' + encodeURIComponent(orderNo);
}

async function restoreOrder(orderNo, reveal, message) {
  if (busy) return;
  busy = true;
  try {
    const status = await request(orderPath(orderNo));
    if (message && (status.payStatus !== 'PENDING' || status.expired)) await load();
    const confirming = pollUntil > 0 && (order?.orderNo || savedSession.orderNo) === orderNo;
    if (!confirming && status.canResume && ['PAGE', 'WAP'].includes(status.payMode)) {
      showCheckout(await request(orderPath(orderNo) + '/payment'));
    } else {
      byId('pay-link').hidden = true;
      showOrder(status);
    }
    if (reveal) {
      if (message && status.payStatus === 'PENDING' && !status.expired) {
        const note = byId('pending-order-note');
        note.textContent = message;
        note.hidden = false;
      }
      focusOrder();
    }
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
  if (!document.hidden && order?.payStatus === 'PENDING' && !order.expired) {
    pollTimer = setTimeout(() => refreshOrder(true), Date.now() < pollUntil ? 5000 : 20000);
  }
}

async function refreshOrder(automatic) {
  if (!order || busy || refreshingOrder) {
    if (automatic) scheduleOrderCheck();
    return;
  }
  const orderNo = order.orderNo;
  const previousStatus = order.payStatus;
  const previousReport = order.manualPaymentReportedAt;
  const wasExpired = order.expired;
  refreshingOrder = true;
  const button = byId('refresh');
  const reportButton = byId('report-payment');
  if (automatic) button.disabled = true;
  else setButtonLoading(button, true);
  reportButton.disabled = true;
  try {
    const status = await request(orderPath(orderNo));
    if (order?.orderNo !== orderNo) return;
    showOrder(status);
    if (!status.canResume) byId('pay-link').hidden = true;
    if ((status.payStatus === 'PAID' && (!automatic || previousStatus !== 'PAID')) ||
        (status.payStatus === 'CANCELLED' && previousStatus !== 'CANCELLED') || (status.expired && !wasExpired)) {
      await load();
      showOrder(status);
    }
    if (!automatic || previousStatus !== status.payStatus || previousReport !== status.manualPaymentReportedAt) await loadHistory();
  } catch (error) {
    if (!automatic) byId('status').textContent = error.message;
  } finally {
    refreshingOrder = false;
    setButtonLoading(button, false);
    reportButton.disabled = false;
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
    const expanded = new Set([...byId('history-list').querySelectorAll('[aria-expanded="true"]')]
      .map(button => button.dataset.orderNo));
    byId('history-list').replaceChildren();
    for (const item of data.content) {
      const row = document.createElement('li');
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'history-order';
      button.dataset.orderNo = item.orderNo;
      button.setAttribute('aria-expanded', 'false');
      button.append(node('strong', item.shopPlanName || orderEntitlement(item)),
        node('span', orderStatus(orderState(item)) + ' · ' + money(item.amountCents)),
        node('small', [displayDate(item.createdAt), item.orderNo].filter(Boolean).join(' · ')));
      const panel = node('div', '');
      panel.className = 'history-order-details';
      panel.id = 'history-order-' + byId('history-list').childElementCount;
      panel.hidden = true;
      button.setAttribute('aria-controls', panel.id);
      button.addEventListener('click', () => {
        if (!panel.hidden) {
          panel.hidden = true;
          button.setAttribute('aria-expanded', 'false');
        } else {
          openHistoryOrder(item, button, panel);
        }
      });
      row.append(button, panel);
      byId('history-list').append(row);
      if (expanded.has(item.orderNo)) openHistoryOrder(item, button, panel);
    }
    byId('history-status').textContent = data.content.length ? '' : (filtered ? '没有符合条件的订单' : '暂无购买记录');
    byId('history-pages').hidden = data.totalPages <= 1;
    byId('history-page').textContent = (historyPage + 1) + ' / ' + data.totalPages;
    byId('history-prev').disabled = data.first;
    byId('history-next').disabled = data.last;
    return data.content;
  } catch (error) {
    if (revision !== historyRevision) return;
    byId('history-status').textContent = error.code ? error.message : '暂时无法读取购买记录，请重试。';
    byId('history-retry').hidden = error.code === 1501;
  }
}

async function openHistoryOrder(item, button, panel) {
  panel.hidden = false;
  button.setAttribute('aria-expanded', 'true');
  if (panel.dataset.loading) return;
  panel.dataset.loading = 'true';
  const message = node('p', '正在读取订单详情…');
  message.setAttribute('role', 'status');
  panel.replaceChildren(message);
  try {
    const detail = await request(orderPath(item.orderNo));
    const details = document.createElement('dl');
    renderOrderDetails(detail, details);
    panel.replaceChildren(details);
    const actions = node('div', '');
    actions.className = 'order-actions';
    if (detail.canResume && !(pollUntil > 0 && savedSession.orderNo === item.orderNo)) {
      const pay = purchaseButton('继续付款', false);
      pay.addEventListener('click', () => resumePayment(item.orderNo, pay, false));
      actions.append(pay);
    }
    if (detail.manualShopOrder && detail.payStatus === 'PENDING' && !detail.expired && !detail.manualPaymentReportedAt) {
      if (storefront?.manualPaymentInstructions) {
        const guide = node('a', '付款指引');
        guide.href = '#manual-payment';
        actions.append(guide);
      }
      for (const [label, action] of [['我已付款', 'report-payment'], ['取消订单', 'cancel']]) {
        const control = purchaseButton(label, false);
        control.className = 'secondary';
        control.addEventListener('click', async () => {
          if (busy || refreshingOrder) return;
          if (action === 'cancel' && !window.confirm('确定取消这笔订单？')) return;
          busy = true;
          setButtonLoading(control, true);
          try {
            const updated = await request(orderPath(item.orderNo) + '/' + action, {});
            if (order?.orderNo === item.orderNo) showOrder(updated);
            await load();
            await loadHistory();
          } catch (error) {
            message.textContent = error.message;
            panel.append(message);
          } finally {
            setButtonLoading(control, false);
            busy = false;
          }
        });
        actions.append(control);
      }
    }
    if (actions.childElementCount) panel.append(actions);
  } catch (error) {
    message.textContent = error.message;
  } finally {
    delete panel.dataset.loading;
  }
}

function applyHistoryFilters() {
  byId('history-list').replaceChildren();
  byId('history-pages').hidden = true;
  loadHistory(0);
}

function beginPayment() {
  if (byId('pay-link').hidden) return false;
  const url = byId('pay-link').href;
  pollUntil = Date.now() + 120000;
  savedSession.pollUntil = pollUntil;
  saveSession();
  showOrder(order);
  scheduleOrderCheck();
  return url;
}

async function resumePayment(orderNo, button, reveal) {
  if (busy) return;
  if (pollUntil > 0 && savedSession.orderNo === orderNo) {
    if (order?.orderNo === orderNo && reveal) focusOrder();
    else if (order?.orderNo !== orderNo) await restoreOrder(orderNo, reveal);
    return;
  }
  busy = true;
  setButtonLoading(button, true);
  try {
    showCheckout(await request(orderPath(orderNo) + '/payment'));
    if (reveal) focusOrder();
    const url = beginPayment();
    if (url) window.location.assign(url);
    else await load();
  } catch (error) {
    const feedback = reveal ? byId('status') : byId('history-status');
    feedback.textContent = error.message;
    if (reveal) feedback.scrollIntoView({block: 'nearest'});
  } finally {
    busy = false;
    setButtonLoading(button, false);
  }
}

async function submit(planId, mode, button) {
  if (busy) return;
  if (order?.planId === planId && order.payStatus === 'PENDING' && !order.expired) {
    const note = byId('pending-order-note');
    note.textContent = pendingOrderMessage;
    note.hidden = false;
    focusOrder();
    return;
  }
  busy = true;
  setButtonLoading(button, true);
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
    const url = mode && beginPayment();
    if (url) {
      window.location.assign(url);
      return;
    }
    if (!mode || order.payStatus === 'PAID') {
      await load();
      showOrder(order);
    }
    await loadHistory(0);
  } catch (error) {
    if (error.code === 1503) {
      busy = false;
      try {
        const data = await load();
        const existing = activeOrders(data).find(item => item.planId === planId && !item.expired);
        if (existing) {
          await restoreOrder(existing.orderNo, true, pendingOrderMessage);
          return;
        }
      } catch (refreshError) {
        byId('status').textContent = refreshError.message;
        return;
      }
    }
    byId('status').textContent = error.message;
    byId('status').scrollIntoView({block: 'nearest'});
  } finally {
    busy = false;
    setButtonLoading(button, false);
    scheduleOrderCheck();
  }
}

byId('refresh').addEventListener('click', () => refreshOrder(false));
byId('cancel-order').addEventListener('click', async event => {
  if (!order || busy || refreshingOrder || !window.confirm('确定取消这笔订单？')) return;
  const button = event.currentTarget;
  let nextOrder;
  busy = true;
  setButtonLoading(button, true);
  try {
    showOrder(await request(orderPath(order.orderNo) + '/cancel', {}));
    const catalog = await load();
    nextOrder = activeOrders(catalog).find(item => item.payStatus === 'PENDING' && !item.expired);
    await loadHistory();
  } catch (error) {
    const message = byId('order-result');
    message.textContent = error.message;
    message.hidden = false;
  } finally {
    setButtonLoading(button, false);
    busy = false;
  }
  if (nextOrder) await restoreOrder(nextOrder.orderNo, false);
});
byId('report-payment').addEventListener('click', async () => {
  if (!order || busy || refreshingOrder) return;
  const button = byId('report-payment');
  const refreshButton = byId('refresh');
  const orderNo = order.orderNo;
  busy = true;
  setButtonLoading(button, true);
  refreshButton.disabled = true;
  try {
    const updated = await request(orderPath(orderNo) + '/report-payment', {});
    if (order?.orderNo === orderNo) showOrder(updated);
    if (updated.payStatus === 'PAID') await load();
    await loadHistory();
  } catch (error) {
    const message = byId('order-result');
    message.textContent = error.message;
    message.hidden = false;
  } finally {
    setButtonLoading(button, false);
    refreshButton.disabled = false;
    busy = false;
  }
});
byId('pay-link').addEventListener('click', event => {
  event.preventDefault();
  const url = beginPayment();
  if (url) window.location.assign(url);
});
function resetCopyFeedback() {
  clearTimeout(copyTimer);
  byId('copy-order').removeAttribute('data-copied');
  byId('copy-feedback').textContent = '';
}

byId('copy-order').addEventListener('click', async () => {
  if (!order) return;
  const orderNo = order.orderNo;
  try {
    await navigator.clipboard.writeText(orderNo);
    if (order?.orderNo !== orderNo || byId('order').hidden) return;
    clearTimeout(copyTimer);
    byId('copy-order').dataset.copied = '';
    byId('copy-feedback').textContent = '订单号已复制';
    copyTimer = setTimeout(resetCopyFeedback, 2000);
  } catch (error) {
    if (order?.orderNo !== orderNo || byId('order').hidden) return;
    const selection = window.getSelection();
    const range = document.createRange();
    range.selectNodeContents(byId('order-number'));
    selection.removeAllRanges();
    selection.addRange(range);
    byId('copy-feedback').textContent = '已选中订单号，请手动复制';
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

byId('catalog-retry').addEventListener('click', () => location.reload());

const cardMotion = matchMedia('(hover: hover) and (pointer: fine) and (prefers-reduced-motion: no-preference)');
byId('plans').addEventListener('pointermove', event => {
  if (!cardMotion.matches || event.pointerType !== 'mouse') return;
  const card = event.target.closest('.plans article');
  if (!card) return;
  const grid = card.parentElement.getBoundingClientRect();
  // Use the untransformed grid coordinates so the tilt does not move its own pointer origin.
  const x = Math.max(0, Math.min(1, (event.clientX - grid.left - card.offsetLeft) / card.offsetWidth));
  const y = Math.max(0, Math.min(1, (event.clientY - grid.top - card.offsetTop) / card.offsetHeight));
  card.style.setProperty('--pointer-x', x * 100 + '%');
  card.style.setProperty('--pointer-y', y * 100 + '%');
  card.style.setProperty('--tilt-x', (.5 - y) * 3 + 'deg');
  card.style.setProperty('--tilt-y', (x - .5) * 3 + 'deg');
  card.dataset.pointer = '';
});

function updateProductNavOverflow(links) {
  links.toggleAttribute('data-more', links.scrollWidth - links.scrollLeft - links.clientWidth > 1);
}

function updateShopNav() {
  const nav = byId('shop-nav');
  if (nav.hidden) return;
  const productLinks = nav.querySelector('.shop-product-links');
  const links = [...nav.querySelectorAll('a')];
  const current = links.find(link => link.hash === location.hash) || links[0];
  for (const link of links) {
    if (link === current) link.setAttribute('aria-current', 'location');
    else link.removeAttribute('aria-current');
  }
  if (!productLinks) return;
  const productSelected = current?.parentElement === productLinks;
  productLinks.style.setProperty('--nav-width', (productSelected ? current.offsetWidth : 0) + 'px');
  if (productSelected) {
    const left = current.offsetLeft;
    const right = left + current.offsetWidth;
    productLinks.style.setProperty('--nav-x', left + 'px');
    if (left < productLinks.scrollLeft) productLinks.scrollLeft = left;
    else if (right > productLinks.scrollLeft + productLinks.clientWidth) {
      productLinks.scrollLeft = right - productLinks.clientWidth;
    }
  }
  updateProductNavOverflow(productLinks);
}

byId('shop-nav').addEventListener('click', event => {
  const link = event.target.closest('a');
  if (!link || event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
  const section = byId(link.hash.slice(1));
  if (!section || section.hidden) return;
  event.preventDefault();
  if (link.hash !== location.hash) history.pushState(null, '', link.hash);
  updateShopNav();
  const heading = section.querySelector('h2') || section;
  heading.tabIndex = -1;
  heading.focus({preventScroll: true});
  section.scrollIntoView({block: 'start', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'});
});

window.addEventListener('hashchange', updateShopNav);
if ('ResizeObserver' in window) new ResizeObserver(updateShopNav).observe(byId('shop-nav'));

load().then(async data => {
  if (preview || !data) return;
  const history = loadHistory();
  const active = activeOrders(data).find(item => item.payStatus === 'PENDING' && !item.expired);
  const orderNo = (savedSession.pollUntil && savedSession.orderNo) || active?.orderNo || savedSession.orderNo;
  if (!order && orderNo) await restoreOrder(orderNo, !!savedSession.pollUntil);
  const recentOrders = await history;
  if (!order) {
    const pending = recentOrders?.find(item => item.payStatus === 'PENDING' && !item.expired);
    if (pending) await restoreOrder(pending.orderNo, false);
  }
})
  .catch(error => {
    if (byId('catalog-notice').hidden) showCatalogNotice('暂时无法读取购买页', error.message, null, true);
  })
  .finally(() => { byId('catalog-skeleton').hidden = true; });
