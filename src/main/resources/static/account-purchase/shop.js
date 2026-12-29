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
let dismissedOrder;
const pendingRequests = new Map(Object.entries(savedSession.pendingRequests || {}));
const previewOrders = new Map();
const previewPointDetails = preview ? examplePointDetails() : null;
let pointDetailsRevision = 0;
const pendingOrderMessage = '此方案已有待处理订单，请先处理原订单。';
const activeOrders = data => preview ? [...previewOrders.values()].filter(item => item.payStatus === 'PENDING')
  : data?.activeOrders ?? data?.pendingBrowserOrders ?? [];
let catalogLayoutFrame;
const catalogLayoutObserver = 'ResizeObserver' in window ? new ResizeObserver(queuePlanAlignment) : null;
window.addEventListener('resize', queuePlanAlignment, {passive: true});

function queuePlanAlignment() {
  if (catalogLayoutFrame) return;
  catalogLayoutFrame = requestAnimationFrame(() => {
    catalogLayoutFrame = undefined;
    for (const grid of byId('plans').querySelectorAll('.plans:not(.single-plan-grid)')) {
      const rows = new Map();
      const cards = [...grid.children];
      for (const card of cards) {
        const row = card.offsetTop;
        const height = card.querySelector('.plan-details').offsetHeight;
        rows.set(row, Math.max(rows.get(row) || 0, height));
      }
      const heights = cards.map(card => rows.get(card.offsetTop));
      cards.forEach((card, index) => card.style.setProperty('--plan-header-height', heights[index] + 'px'));
    }
  });
}

function saveSession() {
  if (preview) return;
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
  query.delete('pageId');
  query.set('storefront', 'true');
  const response = await fetch('/admin/api/account-purchase/preview?' + query, {
    cache: 'no-store',
    headers: {Authorization: 'Bearer ' + (localStorage.getItem('lph_token') || '')}
  });
  const result = await response.json();
  if (!response.ok || result.code !== 0) throw new Error(result.message || '无法读取商城预览，请重新登录后台。');
  return result.data;
}

async function request(path = '', body, key) {
  if (preview) return previewRequest(path, body);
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
  byId('catalog-history').hidden = true;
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
  byId('payment-method-dialog').close();
  byId('point-balance-dialog').close();
  for (const id of ['account', 'order', 'shop-nav', 'shop-history-jump', 'manual-payment', 'pay-link']) byId(id).hidden = true;
  showCatalogNotice('购买会话已过期', '请回到 APP，重新打开购买页。', orderNo);
  if (orderNo || byId('history-list').childElementCount) {
    const history = byId('history');
    history.hidden = false;
    byId('catalog-history').hidden = false;
    byId('history-controls').hidden = byId('history-pages').hidden = byId('history-retry').hidden = true;
    byId('history-status').textContent = '重新进入购买页后可刷新购买记录。';
  }
  byId('catalog-notice-title').focus();
}

function node(tag, value) {
  const element = document.createElement(tag);
  element.textContent = value;
  return element;
}

function appendCatalogInline(parent, text) {
  const inline = /\[([^\]\n]+)\]\(([^()\s]+)\)|\*\*([^*\n]+)\*\*|__([^_\n]+)__|\*([^*\n]+)\*|~~([^~\n]+)~~|`([^`\n]+)`/g;
  let offset = 0;
  for (const match of text.matchAll(inline)) {
    parent.append(text.slice(offset, match.index));
    const [source, label, href, bold, boldUnderscore, italic, deleted, code] = match;
    if (href) {
      const link = node('a', label);
      try {
        if (!/^(?:https?:\/\/|\/(?![\/\\]))/i.test(href)) throw new Error();
        const url = new URL(href, location.origin);
        if (url.username || url.password || !['http:', 'https:'].includes(url.protocol)) throw new Error();
        link.href = url.href;
        link.target = '_blank';
        link.rel = 'noopener noreferrer';
        parent.append(link);
      } catch {
        parent.append(source);
      }
    } else if (bold || boldUnderscore) parent.append(node('strong', bold || boldUnderscore));
    else if (italic) parent.append(node('em', italic));
    else if (deleted) parent.append(node('del', deleted));
    else parent.append(node('code', code));
    offset = match.index + source.length;
  }
  parent.append(text.slice(offset));
}

function catalogMarkdown(text) {
  const body = node('div', '');
  body.className = 'catalog-markdown';
  let paragraph = [];
  let list;
  function flushParagraph() {
    const content = paragraph.join('\n');
    if (content.trim()) {
      const p = node('p', '');
      appendCatalogInline(p, content);
      body.append(p);
    }
    paragraph = [];
  }
  for (const line of text.split(/\r\n?|\n/)) {
    const item = /^ {0,3}(?:(\d{1,9})[.)]|[-+*])[ \t]+(.+)$/.exec(line);
    const heading = /^ {0,3}#{1,6}[ \t]+(.+)$/.exec(line);
    if (item) {
      flushParagraph();
      const tag = item[1] ? 'OL' : 'UL';
      if (list?.tagName !== tag) {
        list = document.createElement(tag);
        if (item[1]) list.start = Number(item[1]);
        body.append(list);
      }
      const entry = node('li', '');
      appendCatalogInline(entry, item[2]);
      list.append(entry);
    } else {
      list = null;
      if (heading) {
        flushParagraph();
        const title = node('h4', '');
        appendCatalogInline(title, heading[1]);
        body.append(title);
      } else {
        paragraph.push(line);
      }
    }
  }
  flushParagraph();
  return body;
}

function renderAccount(data) {
  const member = data.membership || {};
  const membershipName = member.permanent ? '永久授权' : !member.membershipType || member.membershipType === 'vip' ? 'VIP' : member.membershipType;
  byId('membership').textContent = member.active ? membershipName : member.expireAt ? '当前无有效会员' : '未开通';
  const expiry = member.permanent ? '永久有效' : displayDate(member.expireAt);
  byId('account-expiry').textContent = expiry.slice(0, 10);
  byId('account-expiry').title = expiry;
  byId('account-expiry-row').hidden = !expiry;
  renderPointBalance(previewPointDetails?.balancePoints ?? data.balancePoints);
  byId('account').hidden = false;
}

function renderPointBalance(balance) {
  const button = byId('balance');
  const amount = balance == null ? '—' : pointAmount.format(balance);
  button.textContent = amount;
  button.setAttribute('aria-label', '查看可用 AI 点数明细' + (balance == null ? '' : '，' + amount + ' 点'));
}

function examplePointDetails() {
  const now = new Date();
  const dated = (name, status, hours, totalPoints, remainingPoints) => {
    const expiresAt = new Date(now.getTime() + hours * 3600_000).toISOString();
    return {name, status, expiresAt, totalPoints, remainingPoints};
  };
  const groups = [
    {name: '永久点数', status: 'PERMANENT', totalPoints: 4800, remainingPoints: 2650.5},
    dated('创作补给包', 'ACTIVE', 6, 3000, 1850.5),
    dated('每日领取点数', 'ACTIVE', 192, 150.25, 80.25),
    dated('每周领取点数', 'ACTIVE', 192, 300, 300),
    dated('新用户赠点', 'ACTIVE', 8544, 300, 300),
    dated('每月领取点数', 'USED', 360, 1000, 0),
    dated('每日领取点数', 'EXPIRED', -72, 150, 0)
  ];
  return {balancePoints: groups.reduce((total, group) => total + group.remainingPoints, 0),
    asOf: now.toISOString(), groups};
}

function expiryCountdown(expiresAt, asOf) {
  const timestamp = value => Date.parse(/(?:Z|[+-]\d{2}:\d{2})$/i.test(value) ? value : value + 'Z');
  const remaining = timestamp(expiresAt) - timestamp(asOf);
  if (remaining <= 0) return '不足 1 分钟';
  const minutes = Math.ceil(remaining / 60_000);
  const days = Math.floor(minutes / 1440);
  const hours = Math.floor(minutes / 60) % 24;
  return days ? days + ' 天' + (hours ? ' ' + hours + ' 小时' : '') : hours ? hours + ' 小时' : minutes + ' 分钟';
}

function renderPointBalanceGroups(data) {
  const items = data.groups.map(group => {
    const row = node('tr', '');
    row.className = 'point-balance-row';
    if (group.status === 'USED' || group.status === 'EXPIRED') row.classList.add('is-closed');
    const period = node('th', '');
    period.scope = 'row';
    const title = group.name || (group.status === 'PERMANENT' ? '永久点数' : group.expiryDate + ' 到期');
    let note = '永久有效';
    if (group.status === 'EXPIRED') note = '已到期';
    else if (group.expiresAt) {
      const countdown = expiryCountdown(group.expiresAt, data.asOf);
      const prefix = group.status === 'USED' ? '已用完 · ' : '';
      note = prefix + countdown + '后到期';
    }
    const validity = node('small', note);
    if (group.expiresAt) validity.title = displayDate(group.expiresAt);
    period.append(node('strong', title), validity);
    row.append(period, node('td', pointAmount.format(group.totalPoints)),
      node('td', pointAmount.format(group.remainingPoints)));
    return row;
  });
  byId('point-balance-groups').replaceChildren(...items);
  byId('point-balance-table').hidden = false;
}

async function loadPointBalances() {
  const dialog = byId('point-balance-dialog');
  const revision = ++pointDetailsRevision;
  const status = byId('point-balance-status');
  const retry = byId('point-balance-retry');
  status.textContent = '正在读取点数…';
  retry.hidden = true;
  byId('point-balance-table').hidden = true;
  byId('point-balance-groups').replaceChildren();
  try {
    const data = previewPointDetails || await request('/point-balances');
    if (!dialog.open || revision !== pointDetailsRevision) return;
    renderPointBalance(data.balancePoints);
    renderPointBalanceGroups(data);
    status.textContent = '';
  } catch (error) {
    if (!dialog.open || revision !== pointDetailsRevision) return;
    status.textContent = error.message;
    retry.hidden = !token;
  }
}

byId('balance').addEventListener('click', () => {
  byId('point-balance-preview').hidden = !preview;
  byId('point-balance-dialog').showModal();
  void loadPointBalances();
});
byId('point-balance-retry').addEventListener('click', loadPointBalances);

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
  renderAccount(data);
  const online = (data.onlinePaymentChannels || []).includes('ALIPAY');
  const manual = !!data.manualPaymentInstructions;
  const supportsWap = (data.browserPaymentModes || []).includes('WAP');
  const mode = online ? (supportsWap && /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent) ? 'WAP' : 'PAGE') : null;
  byId('manual-payment').hidden = !manual;
  byId('manual-instructions').textContent = data.manualPaymentInstructions || '';
  byId('status').textContent = !online && !manual ? '当前暂无可用的付款方式。' : '';
  const catalog = byId('plans');
  catalogLayoutObserver?.disconnect();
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
      const productBenefits = product.productBenefits || '';
      const section = document.createElement('section');
      section.className = 'product-group';
      const introduction = node('div', '');
      introduction.className = 'product-intro';
      const productCopy = node('div', '');
      productCopy.className = 'product-copy';
      const grid = document.createElement('div');
      grid.className = singlePlan ? 'plans single-plan-grid' : 'plans';
      const anchor = categoryAnchors[product.type];
      section.id = anchor && !namedAnchors.has(anchor) ? anchor : 'catalog-product-' + sections.length;
      if (anchor) namedAnchors.add(anchor);
      const productName = product.productName || categoryNames[product.type] || '商品';
      sections.push({name: productName, id: section.id});
      const productTitle = node('h2', productName);
      productTitle.className = 'product-title';
      introduction.append(productTitle);
      if (product.productDescription?.trim()) productCopy.append(catalogMarkdown(product.productDescription));
      if (!singlePlan && productBenefits.trim()) {
        const sharedBenefits = node('div', '');
        sharedBenefits.className = 'product-benefits';
        const body = catalogMarkdown(productBenefits);
        const parts = productBenefits.split(/(\r?\n(?:[ \t]*\r?\n)+)/);
        const paragraphs = parts.filter((part, index) => index % 2 === 0);
        if (paragraphs.length === 2 && paragraphs.every(text => text.trim() && text.length <= 84)
            && body.children.length === 1 && body.firstElementChild.tagName === 'P') {
          body.classList.add('product-benefits-columns');
          body.replaceChildren(...paragraphs.map(catalogMarkdown));
        }
        sharedBenefits.append(body);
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
        const unavailable = !plan.available || (!online && !manual);
        const checkingPayment = existing && pollUntil > 0 && savedSession.orderNo === existing.orderNo;
        const label = existing ? (checkingPayment ? '查看结果' : '查看订单') :
          alreadyOwned ? '已拥有' : unavailable ? '暂不可购买' :
          sameType ? '续费' : '购买';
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
          const formattedPoints = pointAmount.format(plan.points);
          const value = node('span', '');
          value.className = 'plan-point-value';
          value.style.setProperty('--point-value-length', formattedPoints.length + .65);
          value.append(node('span', formattedPoints), node('small', 'P'));
          quantity.toggleAttribute('data-long-amount', formattedPoints.length >= 9);
          quantity.replaceChildren(value);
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
        const limits = [
          plan.productPurchaseLimit ? '商品限购 ' + plan.productPurchaseLimit + ' 次' : '',
          plan.purchaseLimit ? '此方案限购 ' + plan.purchaseLimit + ' 次' : ''
        ].filter(Boolean);
        const button = planPurchaseButton(plan, existing, label, !existing && (unavailable || alreadyOwned));
        button.toggleAttribute('data-online-payment', online && !existing);
        if (!existing && !button.disabled && manual) button.setAttribute('aria-haspopup', 'dialog');
        if (existing) button.addEventListener('click', () => restoreOrder(existing.orderNo, true, pendingOrderMessage));
        else if (manual) button.addEventListener('click', () => choosePayment(plan, mode, button));
        else button.addEventListener('click', () => submit(plan.id, mode, button));
        const purchase = node('div', '');
        purchase.className = 'plan-checkout';
        purchase.append(button);
        const method = existing ? '该方案有待处理订单' : !button.disabled && !online && manual ? '人工付款' : '';
        if (method) {
          const hint = node('p', method);
          hint.className = 'plan-payment-note';
          purchase.append(hint);
        }
        const copy = node('div', '');
        copy.className = 'plan-copy';
        if (singlePlan) {
          const paragraphs = [productBenefits, plan.benefits].filter(text => text?.trim());
          if (paragraphs.length) {
            const benefits = node('div', '');
            benefits.className = 'plan-benefits';
            for (const text of new Set(paragraphs)) benefits.append(catalogMarkdown(text));
            copy.append(benefits);
          }
        } else if (plan.benefits?.trim()) {
          const benefits = catalogMarkdown(plan.benefits);
          benefits.classList.add('plan-benefits');
          copy.append(benefits);
        }
        if (sameType && !permanent) limits.unshift('续费在当前到期日后叠加');
        if (limits.length) {
          const terms = node('p', limits.join(' · '));
          terms.className = 'plan-payment-note';
          copy.append(terms);
        }
        const header = node('div', '');
        header.className = 'plan-header';
        header.append(details);
        article.append(header, purchase);
        if (copy.childElementCount) article.append(copy);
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
  nav.hidden = !sections.length;
  updateShopNav();
  for (const target of catalog.querySelectorAll('.plans:not(.single-plan-grid), .plans:not(.single-plan-grid) .plan-details')) {
    catalogLayoutObserver?.observe(target);
  }
  queuePlanAlignment();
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
  releaseNavigationTarget();
  setOrderExpanded(true);
  byId('order-title').focus({preventScroll: true});
  byId('order').scrollIntoView({block: 'start'});
}

function setOrderExpanded(expanded) {
  byId('order-panel').hidden = !expanded;
  byId('order-toggle').setAttribute('aria-expanded', String(expanded));
  updateOrderAction();
}

function toggleOrderDetails() {
  const card = byId('order');
  const expanding = byId('order-panel').hidden;
  const previousTop = card.getBoundingClientRect().top;
  setOrderExpanded(expanding);
  if (expanding && card.getBoundingClientRect().top < previousTop - 2) {
    card.scrollIntoView({block: 'start'});
  }
}

function updateOrderAction() {
  const toggle = byId('order-toggle');
  const expanded = toggle.getAttribute('aria-expanded') === 'true';
  toggle.textContent = expanded ? '收起' : '查看';
  byId('order-continue').hidden = expanded || byId('pay-link').hidden;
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
  if (order?.planId === plan.id && order.payStatus === 'PENDING' && !order.expired) {
    restoreOrder(order.orderNo, true, pendingOrderMessage);
    return;
  }
  const dialog = byId('payment-method-dialog');
  const options = byId('payment-options');
  const guide = byId('payment-guide');
  const confirm = byId('payment-method-confirm');
  const title = byId('payment-method-title');
  const error = byId('payment-method-error');
  const packageTitle = plan.type === 'AI_CREDITS' ? pointPackageTitle(plan.name, plan.points) : '';
  function showGuide() {
    options.hidden = true;
    guide.hidden = false;
    confirm.hidden = false;
    title.textContent = packageTitle || '人工付款';
    byId('manual-dialog-instructions').textContent = storefront.manualPaymentInstructions;
    setSupportLink('manual-support');
    if (dialog.open) confirm.focus();
  }
  error.hidden = true;
  title.textContent = packageTitle || '选择付款方式';
  options.hidden = !mode;
  guide.hidden = true;
  confirm.hidden = true;
  byId('payment-method-summary').textContent = packageTitle ? catalogMoney(plan.priceCents)
    : plan.name + ' · ' + catalogMoney(plan.priceCents);
  if (!mode) showGuide();
  dialog.oncancel = event => { if (busy) event.preventDefault(); };
  dialog.querySelector('form').onsubmit = event => {
    const method = event.submitter?.value;
    if (method === 'cancel' && !busy) return;
    event.preventDefault();
    if (busy) return;
    if (method === 'manual') showGuide();
    if (method === 'confirm' || method === 'alipay') {
      error.hidden = true;
      submit(plan.id, method === 'alipay' ? mode : null, button, event.submitter);
    }
  };
  dialog.showModal();
}

function showManualOrder(dialog) {
  const panel = byId('order');
  const view = byId('payment-order-view');
  dialog.querySelector('form').hidden = true;
  view.hidden = false;
  view.prepend(panel);
  dialog.setAttribute('aria-labelledby', 'order-title');
  setOrderExpanded(true);
  byId('order-title').focus({preventScroll: true});
}

function restoreOrderPanel() {
  const view = byId('payment-order-view');
  if (view.hidden) return;
  const dialog = byId('payment-method-dialog');
  byId('shop-history-jump').after(byId('order'));
  view.hidden = true;
  dialog.querySelector('form').hidden = false;
  dialog.setAttribute('aria-labelledby', 'payment-method-title');
  setOrderExpanded(false);
}

byId('payment-method-dialog').addEventListener('close', () => {
  if (byId('payment-order-view').hidden) return;
  restoreOrderPanel();
  if (!byId('order').hidden) byId('order-toggle').focus({preventScroll: true});
});
byId('payment-order-view').addEventListener('click', event => {
  if (!event.target.closest('a[href^="#"]')) return;
  byId('payment-method-dialog').close();
  restoreOrderPanel();
});
byId('payment-order-done').addEventListener('click', () => byId('payment-method-dialog').close());

function previewRequest(path, body) {
  const url = new URL('/preview' + path, location.origin);
  const [, route, orderNo, action] = url.pathname.slice(1).split('/');
  if (body && (path === '/orders' || path === '/checkout')) {
    const plan = storefront.plans.find(item => item.id === body.planId && item.available);
    if (!plan) throw new Error('当前方案不可购买。');
    const manualShopOrder = path === '/orders';
    const item = {
      simulated: true, orderNo: 'SIM-' + (previewOrders.size + 1), type: plan.type,
      planId: plan.id, shopPlanName: plan.name, amountCents: plan.priceCents,
      originalPriceCents: plan.originalPriceCents, points: plan.points, durationMonths: plan.durationMonths,
      membershipDurationDays: plan.durationDays, membershipType: plan.membershipType,
      permanentMembership: plan.type === 'PERMANENT_ACCESS', pointValidityUnit: plan.pointValidityUnit,
      pointValidityAmount: plan.pointValidityAmount, createdAt: new Date().toISOString(),
      payStatus: 'PENDING', payChannel: manualShopOrder ? 'OTHER' : 'ALIPAY', manualShopOrder
    };
    previewOrders.set(item.orderNo, item);
    return manualShopOrder ? item : {order: item};
  }
  if (route === 'orders' && !orderNo) {
    const {searchParams} = url;
    const type = searchParams.get('type');
    const status = searchParams.get('status');
    const content = [...previewOrders.values()].reverse().filter(item =>
      (!type || item.type === type) && (!status || item.payStatus === status));
    const page = Math.max(0, Number(searchParams.get('page')) || 0);
    const totalPages = Math.ceil(content.length / 10);
    return {content: content.slice(page * 10, (page + 1) * 10), number: page, totalPages, first: !page, last: page + 1 >= totalPages};
  }
  const item = previewOrders.get(orderNo);
  if (!item) throw new Error('这笔模拟订单不存在。');
  if (!action && !body) return item;
  if (item.payStatus !== 'PENDING') throw new Error('这笔模拟订单已结束。');
  const now = new Date().toISOString();
  let change;
  if (action === 'report-payment') change = {manualPaymentReportedAt: now};
  else if (action === 'cancel') change = {payStatus: 'CANCELLED', closureStatus: 'CANCELLED'};
  else if (action === 'simulate-paid') change = {payStatus: 'PAID', paidAt: now};
  else throw new Error('该操作在预览中不可用。');
  const updated = {...item, ...change};
  previewOrders.set(orderNo, updated);
  return updated;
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
  if (data.payStatus === 'PENDING' && ((data.simulated && !data.manualShopOrder) ||
      (pollUntil > 0 && savedSession.orderNo === data.orderNo))) return 'CONFIRMING';
  if (data.payStatus === 'CANCELLED') return data.closureStatus || 'CLOSED';
  return data.payStatus;
}

function orderStatus(state) {
  const labels = {PENDING: '待支付', REVIEW: '待核对', CONFIRMING: '支付确认中', PAID: '已到账',
    EXPIRED: '已过期', CANCELLED: '已取消', CLOSED: '已关闭',
    FAILED: '支付失败', REFUNDED: '已退款', PARTIAL_REFUNDED: '部分退款'};
  return labels[state] || state;
}

function pointPackageTitle(name, points) {
  return name?.trim() || (points == null ? 'AI 点数包' : 'AI 点数包 · ' + pointAmount.format(points) + ' 点');
}

function purchaseOrderTitle(data, fallback) {
  return data.points != null || data.type === 'AI_CREDITS' ? pointPackageTitle(data.shopPlanName, data.points)
    : data.shopPlanName || fallback;
}

function orderEntitlement(data) {
  if (data.points != null) return pointAmount.format(data.points) + ' 点';
  if (data.permanentMembership) return '永久授权';
  const duration = membershipDuration(data.durationMonths, data.membershipDurationDays);
  const membership = !data.membershipType || data.membershipType === 'vip' ? 'VIP' : data.membershipType;
  return [duration, membership].filter(Boolean).join(' · ');
}

function renderOrderDetails(data, details, state, inHistory = false) {
  details.replaceChildren();
  function show(label, value) {
    if (value == null || value === '') return;
    const field = document.createElement('div');
    field.append(node('dt', label), node('dd', value));
    details.append(field);
  }
  const validity = data.points != null ? pointValidityLabel(data) : '';
  if (state !== 'PAID' || inHistory)
    show('购买权益', [orderEntitlement(data), validity].filter(Boolean).join(' · '));
  else if (validity) show('点数有效期', validity);
  show('付款方式', data.payChannel === 'ALIPAY' ? '支付宝' : data.payChannel === 'OTHER' ? '人工付款' : data.payChannel);
  if (!inHistory) show('下单时间', displayDate(data.createdAt));
  show('支付时间', displayDate(data.paidAt));
  if (state === 'PENDING') show('付款截止', displayDate(data.expireAt));
  if (state === 'REVIEW') show('提交付款时间', displayDate(data.manualPaymentReportedAt));
  if (data.refundedAmountCents > 0) show('已退金额', catalogMoney(data.refundedAmountCents));
  if (data.pointBatch) {
    show('本批次剩余', pointAmount.format(data.pointBatch.remainingPoints) + ' 点');
    const expiresAt = displayDate(data.pointBatch.expiresAt);
    show('点数到期', expiresAt ? expiresAt + (data.pointBatch.expired ? '（已到期）' : '') : '永久有效');
  }
}

function showOrder(data) {
  const previousOrder = order;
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
  const state = orderState(data);
  const confirmationTimedOut = state === 'CONFIRMING' && pollUntil > 0 && Date.now() >= pollUntil;
  const panel = byId('order');
  panel.hidden = dismissedOrder === data.orderNo;
  panel.dataset.live = String(['PENDING', 'CONFIRMING', 'REVIEW'].includes(state));
  byId('order-title').textContent = purchaseOrderTitle(data, '订单详情');
  byId('order-preview-price').textContent = catalogMoney(data.amountCents);
  const previewNote = byId('order-preview-note');
  previewNote.textContent = confirmationTimedOut ? '可刷新状态确认结果' :
    state === 'REVIEW' ? '已收到付款通知' : '';
  previewNote.hidden = !previewNote.textContent;
  byId('order-dismiss').hidden = state !== 'PAID';
  byId('order-state').textContent = orderStatus(state);
  byId('order-state').dataset.state = state;
  byId('order-simulation').hidden = !data.simulated;
  byId('preview-pay').hidden = !data.simulated || !['CONFIRMING', 'REVIEW'].includes(state);
  if (previousOrder?.orderNo !== data.orderNo) setOrderExpanded(false);
  if (state === 'PAID' && previousOrder?.orderNo === data.orderNo && previousOrder.payStatus !== 'PAID') {
    panel.classList.add('order-arrived');
    setTimeout(() => panel.classList.remove('order-arrived'), 800);
  }
  renderOrderDetails(data, byId('order-details'), state);
  byId('order-number').textContent = '订单号 ' + data.orderNo;
  if (state === 'CONFIRMING') byId('pay-link').hidden = true;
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
  } else if (awaitingManualPayment) {
    message = '按付款指引完成付款后，点击「我已付款」。联系时请附上订单号。';
  } else if (data.payStatus === 'PENDING' && !data.expired && data.payMode && !['PAGE', 'WAP'].includes(data.payMode)) {
    message = '这笔订单从 APP 发起，请在 APP 内继续付款。';
  } else if (['EXPIRED', 'CANCELLED', 'CLOSED'].includes(state)) {
    message = '如果已经付款，请刷新状态或复制订单号联系客服。';
  }
  result.textContent = message;
  result.hidden = !message;
  updateOrderAction();
  if (!byId('payment-order-view').hidden && previousOrder?.orderNo === data.orderNo &&
      orderState(previousOrder) !== state) {
    byId('payment-method-dialog').scrollTop = 0;
    byId('order-title').focus({preventScroll: true});
  }
}

function showCheckout(checkout) {
  showOrder(checkout.order);
  const link = byId('pay-link');
  link.hidden = true;
  link.removeAttribute('href');
  const paymentUrl = checkout.paymentParams?.browserUrl;
  if (!paymentUrl) {
    updateOrderAction();
    return;
  }
  const url = new URL(paymentUrl);
  if (url.protocol !== 'https:') throw new Error('支付地址无效');
  link.href = url.href;
  link.hidden = byId('order-state').dataset.state === 'CONFIRMING';
  updateOrderAction();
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
      if (message) focusOrder();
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
  if (preview) return;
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
    if (!status.canResume) byId('pay-link').hidden = true;
    showOrder(status);
    if ((status.payStatus === 'PAID' && (!automatic || previousStatus !== 'PAID')) ||
        (status.payStatus === 'CANCELLED' && previousStatus !== 'CANCELLED') || (status.expired && !wasExpired)) {
      await load();
      showOrder(status);
    }
    if (!automatic || previousStatus !== status.payStatus || previousReport !== status.manualPaymentReportedAt) await loadHistory();
  } catch (error) {
    if (!automatic) {
      const feedback = byId('order-result');
      feedback.textContent = error.message;
      feedback.hidden = false;
    }
  } finally {
    refreshingOrder = false;
    setButtonLoading(button, false);
    reportButton.disabled = false;
    scheduleOrderCheck();
  }
}

async function loadHistory(page = historyPage) {
  if (!preview && !token) return;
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
    if (!filtered || data.content.length) byId('shop-history-jump').hidden = !data.content.length;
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
      button.append(node('strong', purchaseOrderTitle(item, orderEntitlement(item))),
        node('span', [item.simulated && '模拟', orderStatus(orderState(item)), catalogMoney(item.amountCents)].filter(Boolean).join(' · ')),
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
    if (revision !== historyRevision || (!preview && !token)) return;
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
    renderOrderDetails(detail, details, orderState(detail), true);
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

async function submit(planId, mode, button, modalButton) {
  if (busy) return;
  const dialog = modalButton?.closest('dialog');
  if (order?.planId === planId && order.payStatus === 'PENDING' && !order.expired) {
    dialog?.close();
    const note = byId('pending-order-note');
    note.textContent = pendingOrderMessage;
    note.hidden = false;
    focusOrder();
    return;
  }
  busy = true;
  setButtonLoading(button, true);
  if (modalButton) {
    setButtonLoading(modalButton, true);
    byId('payment-method-cancel').disabled = true;
  }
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
    if (!mode && dialog?.open) showManualOrder(dialog);
    else {
      dialog?.close();
      focusOrder();
    }
    const url = mode && beginPayment();
    if (url) {
      window.location.assign(url);
      return;
    }
    if (preview || !mode || order.payStatus === 'PAID') {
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
          dialog?.close();
          await restoreOrder(existing.orderNo, true, pendingOrderMessage);
          return;
        }
      } catch (refreshError) {
        byId('status').textContent = refreshError.message;
        return;
      }
    }
    const feedback = dialog?.open ? byId(byId('payment-order-view').hidden ? 'payment-method-error' : 'order-result') : byId('status');
    feedback.textContent = error.message;
    feedback.hidden = false;
    feedback.scrollIntoView({block: 'nearest'});
  } finally {
    busy = false;
    setButtonLoading(button, false);
    if (modalButton) {
      setButtonLoading(modalButton, false);
      byId('payment-method-cancel').disabled = false;
    }
    scheduleOrderCheck();
  }
}

byId('order-toggle').addEventListener('click', toggleOrderDetails);
byId('order').addEventListener('click', event => {
  if (!byId('payment-order-view').hidden || event.target.closest('button, a, input, select, textarea, label') ||
      window.getSelection()?.toString()) return;
  toggleOrderDetails();
});
byId('order-continue').addEventListener('click', () => byId('pay-link').click());
byId('order-dismiss').addEventListener('click', () => {
  dismissedOrder = order?.orderNo;
  byId('order').hidden = true;
});
byId('refresh').addEventListener('click', () => refreshOrder(false));
byId('preview-pay').addEventListener('click', async event => {
  if (!preview || !order?.simulated || busy) return;
  const button = event.currentTarget;
  busy = true;
  setButtonLoading(button, true);
  try {
    showOrder(await request(orderPath(order.orderNo) + '/simulate-paid', {}));
    await load();
    await loadHistory();
  } catch (error) {
    byId('order-result').textContent = error.message;
    byId('order-result').hidden = false;
  } finally {
    setButtonLoading(button, false);
    busy = false;
  }
});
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

let navigationTarget = location.hash;
let navigationDestination;
let navigationRestingScroll;
let navFrame;

function queueShopNav() {
  if (navFrame) return;
  navFrame = requestAnimationFrame(() => {
    navFrame = undefined;
    updateShopNav();
  });
}

function linkAtReadingPosition(links, navHeight) {
  const readingLine = Math.max(navHeight + (
    byId('order').matches('[data-live="true"]:not([hidden]):has(#order-panel[hidden])') ? byId('order').offsetHeight : 0
  ) + 20, Math.min(innerHeight * .3, 180));
  const visible = links.flatMap(link => {
    const section = byId(link.hash.slice(1));
    return section && !section.hidden ? [{link, bounds: section.getBoundingClientRect()}] : [];
  });
  const reached = visible.filter(({bounds}) => bounds.top <= readingLine);
  const latest = reached[reached.length - 1];
  const pageEnd = document.documentElement.scrollHeight - innerHeight;
  if (pageEnd > 2 && scrollY >= pageEnd - 2) {
    const lastProduct = visible.slice().reverse().find(({bounds}) =>
      bounds.bottom > readingLine && bounds.top < innerHeight);
    if (lastProduct) return lastProduct.link;
  }
  if (!latest) return visible[0]?.link || links[0];
  // Standalone products can share a row. Keep the selected one until that row leaves the reading line.
  const row = reached.filter(({bounds}) => Math.abs(bounds.top - latest.bounds.top) < 2);
  return row.find(({link}) => link.hasAttribute('aria-current'))?.link || row[0].link;
}

function updateShopNav() {
  const nav = byId('shop-nav');
  if (nav.hidden) {
    document.documentElement.style.removeProperty('--shop-nav-height');
    return;
  }
  const navHeight = nav.offsetHeight;
  nav.toggleAttribute('data-stuck', nav.getBoundingClientRect().top <= 1);
  document.documentElement.style.setProperty('--shop-nav-height', navHeight + 'px');
  if (navigationRestingScroll != null && Math.abs(scrollY - navigationRestingScroll) > 2) releaseNavigationTarget();
  if (navigationDestination != null && Math.abs(scrollY - navigationDestination) <= 2) navigationRestingScroll = scrollY;
  const productLinks = nav.querySelector('.shop-product-links');
  const links = [...nav.querySelectorAll('a')];
  const current = links.find(link => link.hash === navigationTarget) || linkAtReadingPosition(links, navHeight);
  const selectionChanged = !current?.hasAttribute('aria-current');
  for (const link of links) {
    if (link === current) {
      if (selectionChanged) link.setAttribute('aria-current', 'location');
    } else link.removeAttribute('aria-current');
  }
  if (!productLinks) return;
  const productSelected = current?.parentElement === productLinks;
  productLinks.style.setProperty('--nav-width', (productSelected ? current.offsetWidth : 0) + 'px');
  if (productSelected) {
    const left = current.offsetLeft;
    const right = left + current.offsetWidth;
    productLinks.style.setProperty('--nav-x', left + 'px');
    if (selectionChanged && left < productLinks.scrollLeft) productLinks.scrollLeft = left;
    else if (selectionChanged && right > productLinks.scrollLeft + productLinks.clientWidth)
      productLinks.scrollLeft = right - productLinks.clientWidth;
  }
  updateProductNavOverflow(productLinks);
}

function followShopLink(event) {
  const link = event.target.closest('a');
  if (!link || event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
  const section = byId(link.hash.slice(1));
  if (!section || section.hidden) return;
  event.preventDefault();
  if (link.hash !== location.hash) history.pushState(null, '', link.hash);
  releaseNavigationTarget();
  navigationTarget = link.hash;
  updateShopNav();
  const intendedTop = scrollY + section.getBoundingClientRect().top - parseFloat(getComputedStyle(section).scrollMarginTop);
  navigationDestination = Math.max(0, Math.min(intendedTop, document.documentElement.scrollHeight - innerHeight));
  if (Math.abs(scrollY - navigationDestination) <= 2) navigationRestingScroll = scrollY;
  const heading = section.querySelector('h2') || section;
  heading.tabIndex = -1;
  heading.focus({preventScroll: true});
  section.scrollIntoView({block: 'start', behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'});
}

byId('shop-nav').addEventListener('click', followShopLink);
byId('shop-history-jump').addEventListener('click', followShopLink);

window.addEventListener('hashchange', () => {
  releaseNavigationTarget();
  navigationTarget = location.hash;
  queueShopNav();
});
window.addEventListener('scroll', queueShopNav, {passive: true});
window.addEventListener('resize', queueShopNav, {passive: true});
function releaseNavigationTarget() {
  navigationTarget = null;
  navigationDestination = undefined;
  navigationRestingScroll = undefined;
}
window.addEventListener('wheel', releaseNavigationTarget, {passive: true});
window.addEventListener('touchmove', releaseNavigationTarget, {passive: true});
window.addEventListener('pointerdown', event => {
  if (!byId('shop-nav').contains(event.target)) releaseNavigationTarget();
}, {passive: true});
window.addEventListener('keydown', event => {
  if (event.defaultPrevented || event.target.closest?.('input, select, textarea, [contenteditable]')) return;
  if (['ArrowUp', 'ArrowDown', 'PageUp', 'PageDown', 'Home', 'End', ' '].includes(event.key)) releaseNavigationTarget();
});
if ('ResizeObserver' in window) {
  const observeNav = new ResizeObserver(queueShopNav);
  for (const id of ['shop-nav', 'plans', 'history']) observeNav.observe(byId(id));
  const panel = byId('order');
  new ResizeObserver(() => {
    const stickyHeight = panel.dataset.live === 'true' && byId('order-panel').hidden ? panel.offsetHeight : 0;
    document.documentElement.style.setProperty('--order-scroll-offset', stickyHeight + 'px');
    queueShopNav();
  }).observe(panel);
}

load().then(async data => {
  if (!data) return;
  const history = loadHistory();
  if (preview) return history;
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
