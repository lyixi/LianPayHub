var qs = new URLSearchParams(location.search);
var purchaseSession = location.hash.slice(1);
if (/^[a-f0-9]{64}$/.test(purchaseSession)) {
  history.replaceState(null, '', location.pathname + location.search);
} else {
  purchaseSession = '';
}
var pageData = null;
var selectedProduct = null;
var selectedPlan = null;
var selectedChannel = 'ALIPAY';
var fixedUserId = qs.get('userId') || '';
var fixedDeviceCode = qs.get('deviceCode') || '';
var fixedProductType = qs.get('productType') || '';
var fixedProductCode = qs.get('productCode') || '';
var fixedPlanCode = qs.get('planCode') || '';
var fixedPageSlug = qs.get('pageSlug') || '';
var currentSlug = fixedPageSlug || location.pathname.split('/').filter(Boolean).pop();
var filteredProducts = [];
var filteredPlans = [];
var pollTimer = null;

if (qs.get('preview') === '1') {
  var previewPlans = JSON.parse(qs.get('plans') || '[]');
  var previewProduct = {
    id: 1,
    productName: qs.get('name') || '预览商品',
    description: qs.get('desc') || '',
    benefitsText: qs.get('benefits') || ''
  };
  document.getElementById('title').textContent = previewProduct.productName;
  document.getElementById('subtitle').textContent = previewProduct.description || '选择方案后即可查看支付区效果';
  renderBenefits(previewProduct.benefitsText);
  renderContext({ appName: '预览模式' });
  renderProducts([previewProduct], previewPlans);
  renderChannels(['ALIPAY', 'WECHAT']);
} else {
  fetch('/public/purchase-pages/' + encodeURIComponent(currentSlug))
    .then(function (r) { return r.json(); })
    .then(function (res) {
      if (res.code !== 0) throw new Error(res.message || '加载失败');
      pageData = res.data || {};
      document.getElementById('title').textContent = pageData.page.title || '购买页';
      document.getElementById('subtitle').textContent = pageData.page.subtitle || '';
      renderContext(pageData.app || {});
      filteredProducts = (pageData.products || []).filter(function (p) {
        if (fixedProductCode && p.productCode !== fixedProductCode) return false;
        if (fixedProductType && p.productType !== fixedProductType) return false;
        return true;
      });
      if (!filteredProducts.length && pageData.page.defaultProductCode) {
        filteredProducts = (pageData.products || []).filter(function (p) { return p.productCode === pageData.page.defaultProductCode; });
      }
      var productIds = filteredProducts.map(function (p) { return Number(p.id); });
      filteredPlans = (pageData.plans || []).filter(function (plan) {
        if (productIds.indexOf(Number(plan.productId || 1)) < 0) return false;
        if (fixedPlanCode && plan.planCode !== fixedPlanCode) return false;
        return true;
      });
      if (!fixedPlanCode && pageData.page.defaultPlanCode) {
        var preferred = filteredPlans.filter(function (plan) { return plan.planCode === pageData.page.defaultPlanCode; });
        if (preferred.length) filteredPlans = preferred.concat(filteredPlans.filter(function (plan) { return plan.planCode !== pageData.page.defaultPlanCode; }));
      }
      renderProducts(filteredProducts, filteredPlans);
      renderChannels(pageData.payChannels || ['ALIPAY']);
      if (pageData.page.defaultPayChannel) selectedChannel = pageData.page.defaultPayChannel;
    })
    .catch(function (err) {
      document.getElementById('products').innerHTML = '<div class="empty">' + escapeHtml(err.message) + '</div>';
    });
}

document.getElementById('payBtn').addEventListener('click', submitPurchase);

function renderBenefits(text) {
  var box = document.getElementById('benefits');
  var items = String(text || '').split(/\n+/).map(function (x) { return x.trim(); }).filter(Boolean);
  if (!items.length) {
    box.classList.add('hidden');
    box.innerHTML = '';
    return;
  }
  box.classList.remove('hidden');
  box.innerHTML = items.map(function (item) { return '<div>' + escapeHtml(item) + '</div>'; }).join('');
}

function renderContext(app) {
  var bindText = fixedUserId ? '当前将为你的账号开通' : (fixedDeviceCode ? '当前将为你的设备开通' : '等待程序传入账号或设备信息');
  document.getElementById('contextBox').innerHTML =
    '<div><strong>' + escapeHtml(app.appName || '') + '</strong></div>' +
    '<div class="hint" style="margin-top:8px">' + escapeHtml(bindText) + '</div>' +
    '<div class="hint" style="margin-top:8px">身份信息由程序自动携带，无需手动输入。</div>';
}

function renderProducts(products, plans) {
  var categories = {VIP: "订阅会员", PERMANENT_ACCESS: "永久授权", AI_CREDITS: "AI 点数"};
  var groups = new Map();
  products.forEach(function (product) {
    var name = (product.displayGroup || '').trim() || categories[product.productType] || '商品';
    if (!groups.has(name)) groups.set(name, []);
    groups.get(name).push(product);
  });
  function productCard(product) {
    var rows = plans.filter(function (plan) { return Number(plan.productId || 1) === Number(product.id || 1); });
    return '<section class="product">' +
      '<h2>' + escapeHtml(product.productName) + '</h2>' +
      '<p class="muted">' + escapeHtml(product.description || '') + '</p>' +
      (product.benefitsText ? '<div class="meta">' + escapeHtml(product.benefitsText).replace(/\n/g, '<br>') + '</div>' : '') +
      '<div class="plans">' + rows.map(function (plan) {
        var planBenefits = plan.benefitsText || product.benefitsText || '';
        var duration = plan.creditAmount ? pointPlanDuration(product, plan) : membershipPlanDuration(plan);
        return '<article class="plan" data-plan-id="' + plan.id + '" onclick="selectPlan(\'' + encodeURIComponent(JSON.stringify(product)).replace(/'/g, '%27') + '\',\'' + encodeURIComponent(JSON.stringify(plan)).replace(/'/g, '%27') + '\')">' +
          (plan.badgeText ? '<span class="badge">' + escapeHtml(plan.badgeText) + '</span>' : '') +
          '<div class="price">¥' + (Number(plan.priceCents || 0) / 100).toFixed(2) + '</div>' +
          (plan.originalPriceCents ? '<div class="origin-price">¥' + (Number(plan.originalPriceCents) / 100).toFixed(2) + '</div>' : '') +
          '<div><strong>' + escapeHtml(plan.planName || '') + '</strong></div>' +
          '<div class="meta">' +
            (duration ? '有效期 ' + escapeHtml(duration) + '<br>' : '') +
            (plan.creditAmount ? ('AI 点数 ' + plan.creditAmount + '<br>') : '') +
            (planBenefits ? escapeHtml(planBenefits).replace(/\n/g, '<br>') : '') +
          '</div>' +
        '</article>';
      }).join('') + '</div>' +
    '</section>';
  }
  var html = Array.from(groups.values(), function (group) {
    return group.map(productCard).join('');
  }).join('');
  document.getElementById('products').innerHTML = html || '<div class="empty">暂无可购买商品</div>';
  if (!selectedPlan) {
    var firstPlan = plans && plans.length ? plans[0] : null;
    var firstProduct = firstPlan && products.find(function (product) {
      return Number(product.id || 1) === Number(firstPlan.productId || 1);
    });
    if (firstProduct && firstPlan) {
      selectPlan(encodeURIComponent(JSON.stringify(firstProduct)).replace(/'/g, '%27'), encodeURIComponent(JSON.stringify(firstPlan)).replace(/'/g, '%27'));
    }
  }
}

function membershipPlanDuration(plan) {
  return [plan.durationMonths > 0 ? plan.durationMonths + ' 个月' : '',
    plan.durationDays > 0 ? plan.durationDays + ' 天' : ''].filter(Boolean).join(' ');
}

function pointPlanDuration(product, plan) {
  var unit = plan.pointValidityUnit;
  var amount = plan.pointValidityAmount;
  if (!unit || unit === 'PRODUCT') {
    unit = product.pointValidityUnit;
    amount = product.pointValidityAmount;
  }
  if (!unit || unit === 'APP') {
    unit = 'DAY';
    amount = pageData && pageData.app ? pageData.app.pointValidityDays : null;
  }
  if (unit === 'PERMANENT') return '永久';
  var units = {YEAR: '年', MONTH: '个月', WEEK: '周', DAY: '天', HOUR: '小时'};
  return amount && units[unit] ? amount + ' ' + units[unit] : '';
}

function renderChannels(channels) {
  var box = document.getElementById('channelBox');
  var list = (channels || []).length ? channels : ['ALIPAY'];
  box.innerHTML = '<div class="hint" style="margin-bottom:10px">选择支付方式</div>' + list.map(function (channel, index) {
    var active = selectedChannel ? selectedChannel === channel : index === 0;
    if (active) selectedChannel = channel;
    return '<label class="channel-option' + (active ? ' active' : '') + '">' +
      '<input type="radio" name="payChannel" value="' + escapeHtml(channel) + '"' + (active ? ' checked' : '') + ' onchange="selectChannel(\'' + escapeHtml(channel) + '\',this)">' +
      '<span>' + channelLabel(channel) + '</span>' +
    '</label>';
  }).join('');
}

function channelLabel(channel) {
  return channel === 'ALIPAY' ? '支付宝支付' : (channel === 'WECHAT' ? '微信支付' : channel);
}

function selectChannel(channel, input) {
  selectedChannel = channel;
  Array.prototype.forEach.call(document.querySelectorAll('.channel-option'), function (item) { item.classList.remove('active'); });
  if (input && input.parentNode) input.parentNode.classList.add('active');
}

function selectPlan(productEncoded, planEncoded) {
  selectedProduct = JSON.parse(decodeURIComponent(String(productEncoded || '{}')));
  selectedPlan = JSON.parse(decodeURIComponent(String(planEncoded || '{}')));
  Array.prototype.forEach.call(document.querySelectorAll('.plan'), function (item) { item.classList.remove('active'); });
  var active = document.querySelector('.plan[data-plan-id="' + selectedPlan.id + '"]');
  if (active) active.classList.add('active');
  renderBenefits(selectedPlan.benefitsText || selectedProduct.benefitsText || '');
  renderSelection();
}

function renderSelection() {
  var box = document.getElementById('selectionBox');
  if (!selectedPlan) {
    box.className = 'selection-box empty';
    box.innerHTML = '请先选择一个方案';
    document.getElementById('payBtn').disabled = true;
    return;
  }
  box.className = 'selection-box';
  var duration = selectedPlan.creditAmount ? pointPlanDuration(selectedProduct, selectedPlan) : membershipPlanDuration(selectedPlan);
  box.innerHTML = '<div class="hint">当前已选</div>' +
    '<div class="price">¥' + (Number(selectedPlan.priceCents || 0) / 100).toFixed(2) + '</div>' +
    (selectedPlan.originalPriceCents ? '<div class="origin-price">¥' + (Number(selectedPlan.originalPriceCents) / 100).toFixed(2) + '</div>' : '') +
    '<div><strong>' + escapeHtml(selectedProduct.productName || '') + ' / ' + escapeHtml(selectedPlan.planName || '') + '</strong></div>' +
    '<div class="meta">' +
      (duration ? '有效期 ' + escapeHtml(duration) + '<br>' : '') +
      (selectedPlan.creditAmount ? ('AI 点数 ' + selectedPlan.creditAmount + '<br>') : '') +
      ((selectedPlan.benefitsText || selectedProduct.benefitsText) ? escapeHtml(selectedPlan.benefitsText || selectedProduct.benefitsText).replace(/\n/g, '<br>') : '') +
    '</div>';
  document.getElementById('payBtn').disabled = false;
}

function stopPolling() {
  if (pollTimer) {
    window.clearInterval(pollTimer);
    pollTimer = null;
  }
}

function renderFinalResult(data) {
  var box = document.getElementById('finalResult');
  box.classList.remove('hidden');
  box.innerHTML = '<div><strong>支付已完成</strong></div>' +
    '<div style="margin-top:8px">订单号：' + escapeHtml(data.orderNo || '') + '</div>' +
    (data.tradeNo ? '<div style="margin-top:8px">交易号：' + escapeHtml(data.tradeNo) + '</div>' : '') +
    '<div class="hint" style="margin-top:8px">权益通常会在几秒内自动生效，如未生效可返回应用刷新状态。</div>';
}

function pollOrder(orderNo, silent) {
  var box = document.getElementById('statusResult');
  box.classList.remove('hidden');
  fetch('/public/purchase-orders/' + encodeURIComponent(orderNo)).then(function (r) { return r.json(); }).then(function (res) {
    if (res.code !== 0) throw new Error(res.message || '查询订单失败');
    var data = res.data || {};
    box.innerHTML = '<div><strong>订单状态：</strong>' + escapeHtml(data.payStatus || '-') + '</div>' +
      (data.tradeNo ? '<div style="margin-top:8px"><strong>交易号：</strong>' + escapeHtml(data.tradeNo) + '</div>' : '') +
      '<div style="margin-top:8px" class="hint">支付完成后会自动跳到成功状态，也可以手动刷新。</div>';
    if (data.payStatus === 'PAID') {
      stopPolling();
      renderFinalResult(data);
    }
  }).catch(function (err) {
    if (!silent) box.innerHTML = '<div>' + escapeHtml(err.message) + '</div>';
  });
}

function startPolling(orderNo) {
  stopPolling();
  pollOrder(orderNo, true);
  pollTimer = window.setInterval(function () { pollOrder(orderNo, true); }, 3000);
}

function submitPurchase() {
  if (!selectedPlan || !selectedProduct) return;
  var result = document.getElementById('payResult');
  var statusBox = document.getElementById('statusResult');
  var finalBox = document.getElementById('finalResult');
  result.classList.remove('hidden');
  statusBox.classList.add('hidden');
  finalBox.classList.add('hidden');
  finalBox.innerHTML = '';
  if (qs.get('preview') === '1') {
    result.innerHTML = '<div>预览模式下不真实下单。</div><div style="margin-top:8px">这里会展示订单号、二维码链接、打开支付页按钮和状态区域。</div>';
    return;
  }
  if (!purchaseSession && !fixedDeviceCode) {
    result.innerHTML = '<div>请从应用重新打开购买页，获取有效购买会话或设备码。</div>';
    return;
  }
  fetch('/public/purchase-orders', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Purchase-Session': purchaseSession },
    body: JSON.stringify({
      pageSlug: pageData.page.pageSlug,
      productId: selectedProduct.id,
      productCode: selectedProduct.productCode,
      productType: selectedProduct.productType,
      planId: selectedPlan.id,
      planCode: selectedPlan.planCode,
      userId: fixedUserId ? Number(fixedUserId) : null,
      deviceCode: fixedDeviceCode || null,
      payChannel: selectedChannel
    })
  }).then(function (r) { return r.json(); }).then(function (res) {
    if (res.code !== 0) throw new Error(res.message || '下单失败');
    var data = res.data || {};
    var params = data.paymentParams || {};
    var payUrl = params.qrCode || params.payUrl || params.browserUrl || '';
    result.innerHTML = '<div>订单号：' + escapeHtml(data.orderNo || '') + '</div>' +
      '<div style="margin-top:8px">支付链接：' + (payUrl ? '<a href="' + escapeHtml(payUrl) + '" target="_blank" rel="noopener">' + escapeHtml(payUrl) + '</a>' : '暂无') + '</div>' +
      '<div class="actions" style="margin-top:12px">' +
      (payUrl ? '<a class="secondary" href="' + escapeHtml('/pay.html?orderNo=' + encodeURIComponent(data.orderNo) + '&payUrl=' + encodeURIComponent(payUrl)) + '" target="_blank">打开支付页</a>' : '') +
      '<button type="button" class="secondary" onclick="pollOrder(\'' + escapeHtml(data.orderNo) + '\')">刷新状态</button>' +
      '</div>';
    startPolling(data.orderNo);
  }).catch(function (err) {
    result.innerHTML = '<div>' + escapeHtml(err.message) + '</div>';
  });
}

function escapeHtml(value) {
  return String(value == null ? '' : value).replace(/[&<>"']/g, function (c) {
    return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#039;' }[c];
  });
}
