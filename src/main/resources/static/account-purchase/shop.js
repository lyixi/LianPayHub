'use strict';

const byId = id => document.getElementById(id);
const token = location.hash.slice(1);
const preview = !token && new URLSearchParams(location.search).get('preview') === '1';
if (token) history.replaceState(null, '', location.pathname);
const money = cents => '¥' + (cents / 100).toFixed(2);
let order;
let busy = false;
let historyPage = 0;
const pendingRequests = new Map();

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
  if (!response.ok || result.code !== 0) throw new Error(result.message || '请求失败');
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
  byId('status').textContent = data.plans.length ? '' : '当前没有可购买的套餐。';
  byId('plans').replaceChildren();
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
    section.append(node('h2', product.productName || (product.type === 'VIP' ? '会员套餐' : 'AI 点数套餐')));
    if (product.productDescription) section.append(node('p', product.productDescription));
    if (product.productBenefits) section.append(node('p', product.productBenefits));
    section.append(grid);
    for (const plan of plans) {
      const article = document.createElement('article');
      const price = node('p', money(plan.priceCents));
      price.className = 'price';
      if (plan.originalPriceCents > plan.priceCents) price.append(node('del', money(plan.originalPriceCents)));
      const online = (data.onlinePaymentChannels || []).includes('ALIPAY');
      const button = node('button', preview ? (plan.available ? '购买预览' : '当前不可购买') : online ? '支付宝支付' : '创建人工订单');
      button.type = 'button';
      button.disabled = preview;
      button.addEventListener('click', () => submit(plan.id, online));
      const duration = plan.durationMonths ? plan.durationMonths + ' 个月' : plan.durationDays + ' 天';
      const terms = plan.type === 'VIP' ? duration + ' · ' + (plan.membershipType || 'VIP') + ' · 等级 ' + (plan.membershipLevel || 1)
        : plan.type === 'AI_CREDITS' ? plan.points + ' 点，' + data.pointValidityDays + ' 天有效' : '';
      article.append(node('h3', plan.name));
      if (terms) article.append(node('p', terms));
      article.append(price);
      if (plan.benefits) article.append(node('p', plan.benefits));
      article.append(button);
      grid.append(article);
    }
    byId('plans').append(section);
  }
}

function displayDate(value) {
  return value ? value.replace('T', ' ').slice(0, 16) : '';
}

function orderStatus(data) {
  const labels = {PENDING: '待人工确认付款', PAID: '已支付', CANCELLED: '订单已关闭',
    REFUNDED: '已退款', PARTIAL_REFUNDED: '部分退款'};
  return data.payStatus === 'PENDING' && data.payChannel === 'ALIPAY'
    ? '待支付' : labels[data.payStatus] || data.payStatus;
}

function showOrder(data) {
  order = data;
  byId('order').hidden = false;
  byId('order-state').textContent = orderStatus(data) + ' · ' + money(data.amountCents);
  byId('order-number').textContent = '订单号 ' + data.orderNo;
}

async function loadHistory(page = historyPage) {
  byId('history').hidden = false;
  byId('history-status').textContent = '正在读取购买记录…';
  byId('history-prev').disabled = byId('history-next').disabled = true;
  try {
    const data = await request('/orders?page=' + page + '&size=10');
    historyPage = data.number;
    byId('history-list').replaceChildren();
    for (const item of data.content) {
      const row = node('li', '');
      const description = item.points != null ? item.points + ' 点' :
        item.durationMonths ? item.durationMonths + ' 个月会员' :
        item.membershipDurationDays ? item.membershipDurationDays + ' 天会员' : '会员订单';
      row.append(node('strong', item.shopPlanName || description),
        node('span', orderStatus(item) + ' · ' + money(item.amountCents)),
        node('small', [displayDate(item.createdAt), item.orderNo].filter(Boolean).join(' · ')));
      byId('history-list').append(row);
    }
    byId('history-status').textContent = data.content.length ? '' : '暂无购买记录';
    byId('history-pages').hidden = data.totalPages <= 1;
    byId('history-page').textContent = (historyPage + 1) + ' / ' + data.totalPages;
    byId('history-prev').disabled = data.first;
    byId('history-next').disabled = data.last;
  } catch (error) {
    byId('history-status').textContent = error.message;
    byId('history-prev').disabled = historyPage === 0;
    byId('history-next').disabled = false;
  }
}

async function submit(planId, online) {
  if (busy) return;
  busy = true;
  const buttons = [...byId('plans').querySelectorAll('button')];
  buttons.forEach(button => { button.disabled = true; });
  try {
    const operation = (online ? 'online:' : 'manual:') + planId;
    if (!pendingRequests.has(operation)) {
      const bytes = crypto.getRandomValues(new Uint8Array(16));
      pendingRequests.set(operation, Array.from(bytes, byte => byte.toString(16).padStart(2, '0')).join(''));
    }
    const key = pendingRequests.get(operation);
    byId('pay-link').hidden = true;
    byId('status').textContent = '';
    if (!online) {
      showOrder(await request('/orders', {planId}, key));
      pendingRequests.delete(operation);
      await loadHistory(0);
      return;
    }
    const checkout = await request('/checkout', {planId, payChannel: 'ALIPAY', payMode: 'PAGE'}, key);
    showOrder(checkout.order);
    if (!checkout.paymentParams.browserUrl) {
      pendingRequests.delete(operation);
      if (order.payStatus === 'PAID') await load();
      await loadHistory(0);
      return;
    }
    const url = new URL(checkout.paymentParams.browserUrl);
    if (url.protocol !== 'https:') throw new Error('支付地址无效');
    const link = byId('pay-link');
    link.href = url.href;
    link.hidden = false;
    pendingRequests.delete(operation);
    await loadHistory(0);
  }
  catch (error) { byId('status').textContent = error.message; }
  finally { busy = false; buttons.forEach(button => { button.disabled = false; }); }
}

byId('refresh').addEventListener('click', async event => {
  const button = event.currentTarget;
  button.disabled = true;
  try {
    showOrder(await request('/orders/' + encodeURIComponent(order.orderNo)));
    if (order.payStatus !== 'PENDING') byId('pay-link').hidden = true;
    if (order.payStatus === 'PAID') await load();
    await loadHistory();
  } catch (error) { byId('order-state').textContent = error.message; }
  finally { button.disabled = false; }
});

byId('history-prev').addEventListener('click', () => loadHistory(historyPage - 1));
byId('history-next').addEventListener('click', () => loadHistory(historyPage + 1));
load().then(() => { if (!preview) return loadHistory(); })
  .catch(error => { byId('status').textContent = error.message; });
