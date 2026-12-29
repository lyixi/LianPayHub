var themeOptions = ["dark", "light"];
var accentOptions = ["atelier", "teal", "blue", "gold", "rose", "violet"];

var state = {
  token: localStorage.getItem("lph_token") || "",
  view: localStorage.getItem("lph_view") || "dashboard",
  pageByView: {},
  filtersByView: {},
  appScope: "",
  channelsTab: localStorage.getItem("lph_channels_tab") || "payment",
  commerceTab: localStorage.getItem("lph_commerce_tab") || "products",
  logTab: "admin-operations",
  theme: localStorage.getItem("lph_theme") || "light",
  accent: localStorage.getItem("lph_accent") || "atelier"
};

var titles = {
  dashboard: "运行总览",
  apps: "应用管理",
  channels: "平台能力",
  commerce: "交易中心",
  users: "用户账户",
  bindings: "账号绑定",
  devices: "设备资产",
  members: "会员权益",
  callbacks: "回调记录",
  launches: "启动记录",
  adapter: "适配报告",
  logs: "审计日志",
  admins: "管理员",
  tools: "诊断工具"
};

var displayLabels = {
  ALIPAY: "支付宝",
  WECHAT: "微信支付",
  AGGREGATE: "聚合支付",
  OTHER: "其他",
  STANDARD: "标准 APP",
  DEVICE_ONLY: "设备码 APP",
  ADAPTER: "适配上报 APP",
  MEMBERSHIP: "会员套餐",
  FEATURE: "功能套餐",
  VIP: "订阅会员",
  PERMANENT_ACCESS: "永久授权",
  AI_CREDITS: "AI点数",
  METERED_RECHARGE: "按量充值",
  MEMBERSHIP_DURATION: "会员时长",
  CREDIT_GRANT: "点数发放",
  POINT_BENEFIT_WELCOME: "新用户赠点",
  POINT_BENEFIT_DAILY: "每日领取",
  POINT_BENEFIT_WEEKLY: "每周领取",
  POINT_BENEFIT_MONTHLY: "每月领取",
  MANUAL_PAYMENT_REPORTED: "已提交付款",
  MANUAL: "人工处理",
  USER: "用户",
  DEVICE: "设备",
  MOBILE: "手机号",
  MOBILE_LOGIN: "手机号登录",
  DEVICE_BIND: "设备绑定",
  ENABLED: "启用",
  DISABLED: "停用",
  ACTIVE: "有效",
  EXPIRED: "已过期",
  CANCELLED: "已取消",
  PENDING: "待处理",
  PAID: "已支付",
  FAILED: "失败",
  SUCCESS: "成功",
  PARTIAL_REFUNDED: "部分退款",
  REFUNDED: "已退款",
  BOUND: "已绑定",
  UNBOUND: "未绑定",
  VERIFIED: "已验签",
  IGNORED: "已忽略",
  RECEIVED: "已接收",
  PROCESSED: "已处理",
  ORDER_CREATED: "订单创建",
  ORDER_CLOSED: "订单关闭",
  PAYMENT_SUCCESS: "支付成功",
  PAYMENT_FAILED: "支付失败",
  REFUND_CREATED: "退款创建",
  REFUND_SUCCESS: "退款成功",
  REFUND_FAILED: "退款失败",
  SYSTEM: "系统",
  ADMIN: "管理员",
  CHANNEL: "支付渠道",
  SMS: "短信",
  EMAIL: "邮件",
  AI: "AI",
  PAYMENT: "支付",
  CAPTCHA: "验证码",
  SEARCH: "搜索",
  PACKAGE: "套餐",
  ORDER: "订单",
  "aliyun": "阿里云",
  "tencent": "腾讯云",
  "aggregate": "HTTP 聚合平台",
  "local": "本地日志",
  "smtp": "SMTP 邮箱",
  "aliyun-dm": "阿里云邮件推送",
  "tencent-ses": "腾讯云 SES",
  "sendcloud": "SendCloud",
  "mailgun": "Mailgun",
  "api2d": "API2D",
  "deepseek": "DeepSeek",
  "acedata": "ACE Data",
  "moacode": "MoaCode",
  "bocha": "博查搜索"
};

var analyticsMetricLabels = {
  ORDER_COUNT: "订单数",
  PAID_ORDER_COUNT: "支付订单数",
  PAID_AMOUNT: "支付金额",
  LAUNCH_COUNT: "启动数",
  LOGIN_COUNT: "登录数",
  REFUND_COUNT: "退款数",
  REFUND_AMOUNT: "退款金额",
  ADAPTER_REPORT_COUNT: "适配上报",
  NEW_USER_COUNT: "新增用户",
  NEW_DEVICE_COUNT: "新增设备"
};

var analyticsGranularityLabels = {
  DAY: "按日",
  MONTH: "按月",
  YEAR: "按年"
};

var paymentProviderDefaults = {
  ALIPAY: "alipay",
  WECHAT: "wechat",
  AGGREGATE: "aggregate",
  OTHER: "other"
};

var aiPlatformDefaults = {
  compatible: {
    displayName: "OpenAI 兼容接口", baseUrl: "", consoleBaseUrl: "",
    publicId: "compatible", publicName: "OpenAI 兼容接口", publicFamily: "OpenAI 兼容",
    defaultModel: "", authScheme: "bearer", billingMode: "internal_ledger",
    supportsChatCompletions: true, supportsStreaming: false, supportsImages: true,
    docs: ""
  },
  acedata: {
    displayName: "ACE Data", baseUrl: "https://api.acedata.cloud", consoleBaseUrl: "",
    publicId: "acedata", publicName: "ACE Data", publicFamily: "ACE Data",
    defaultModel: "gpt-4o-mini", authScheme: "bearer", billingMode: "provider_balance",
    supportsChatCompletions: true, supportsStreaming: false, supportsImages: true,
    supportsVideos: true, supportsAudio: true,
    docs: "https://platform.acedata.cloud/documents/openai-chat-completions",
    keyUrl: "https://platform.acedata.cloud/console/credentials",
    applicationsUrl: "https://platform.acedata.cloud/console/applications",
    platformTokensUrl: "https://platform.acedata.cloud/console/platform-tokens"
  },
  api2d: {
    displayName: "API2D",
    baseUrl: "https://openai.api2d.net",
    publicId: "official-1",
    publicName: "API2D",
    publicFamily: "OpenAI",
    defaultModel: "gpt-5-mini",
    authScheme: "bearer",
    billingMode: "provider_balance",
    supportsChatCompletions: true,
    supportsStreaming: true,
    supportsImages: true,
    docs: "https://api2d-doc.apifox.cn/api-84804178",
    keyUrl: "https://api2d.com/dashboard"
  },
  deepseek: {
    displayName: "DeepSeek",
    baseUrl: "https://api.deepseek.com/v1",
    consoleBaseUrl: "https://platform.deepseek.com/",
    publicId: "official-deepseek",
    publicName: "DeepSeek",
    publicFamily: "DeepSeek",
    defaultModel: "deepseek-flash",
    authScheme: "bearer",
    billingMode: "internal_ledger",
    supportsChatCompletions: true,
    supportsStreaming: false,
    supportsImages: false,
    docs: "https://api-docs.deepseek.com",
    keyUrl: "https://platform.deepseek.com/api_keys"
  },
  moacode: {
    displayName: "MoaCode",
    baseUrl: "https://moacode.org/v1",
    consoleBaseUrl: "https://moacode.org",
    publicId: "moacode",
    publicName: "MoaCode",
    publicFamily: "MoaCode",
    defaultModel: "gpt-6.2-sol",
    authScheme: "bearer",
    billingMode: "internal_ledger",
    supportsChatCompletions: true,
    supportsStreaming: false,
    supportsImages: true,
    docs: "https://moacode.org/docs",
    keyUrl: "https://moacode.org/access",
    accountUrl: "https://moacode.org/dashboard"
  },
};

var searchPlatformDefaults = {
  bocha: {
    displayName: "博查搜索",
    baseUrl: "https://api.bochaai.com",
    consoleBaseUrl: "",
    endpointPath: "/v1/web-search",
    defaultCount: 10,
    timeoutSeconds: 30,
    freshness: "",
    credentialJson: "{}"
  }
};

var notificationDefaults = {
  SMS: {
    aliyun: {
      displayName: "阿里云短信",
      senderName: "",
      senderAddress: "",
      endpoint: "dysmsapi.aliyuncs.com",
      templateCode: "SMS_123456",
      accessKeyId: "",
      accessKeySecret: "",
      secretId: "",
      secretKey: "",
      sdkAppId: "",
      region: "cn-hangzhou",
      configJson: "{}",
      credentialJson: ""
    },
    tencent: {
      displayName: "腾讯云短信",
      senderName: "",
      senderAddress: "",
      endpoint: "sms.tencentcloudapi.com",
      templateCode: "123456",
      accessKeyId: "",
      accessKeySecret: "",
      secretId: "",
      secretKey: "",
      sdkAppId: "",
      region: "ap-guangzhou",
      configJson: '{"templateParamKeys":["code"]}',
      credentialJson: ""
    },
    aggregate: {
      displayName: "聚合短信",
      senderName: "懒一夕",
      senderAddress: "懒一夕",
      endpoint: "https://sms-provider.example.com",
      templateCode: "LOGIN_CODE",
      accessKeyId: "",
      accessKeySecret: "",
      secretId: "",
      secretKey: "",
      sdkAppId: "",
      region: "",
      configJson: '{"apiKeyHeader":"X-API-Key","extraBody":{}}',
      credentialJson: '{"apiKey":""}'
    },
    local: {
      displayName: "本地日志短信",
      senderName: "懒一夕",
      senderAddress: "懒一夕",
      endpoint: "",
      templateCode: "",
      accessKeyId: "",
      accessKeySecret: "",
      secretId: "",
      secretKey: "",
      sdkAppId: "",
      region: "",
      configJson: "{}",
      credentialJson: ""
    }
  },
  EMAIL: {
    smtp: {
      displayName: "SMTP 邮箱",
      senderName: "懒一夕",
      senderAddress: "noreply@example.com",
      endpoint: "smtp.example.com",
      configJson: '{"host":"smtp.example.com","port":465,"ssl":true,"smtpAuth":true}',
      credentialJson: '{"username":"","password":""}'
    },
    "aliyun-dm": {
      displayName: "阿里云邮件推送",
      senderName: "懒一夕",
      senderAddress: "noreply@example.com",
      endpoint: "dm.aliyuncs.com",
      configJson: '{"accountName":"","regionId":"cn-hangzhou"}',
      credentialJson: '{"accessKeyId":"","accessKeySecret":""}'
    },
    "tencent-ses": {
      displayName: "腾讯云 SES",
      senderName: "懒一夕",
      senderAddress: "noreply@example.com",
      endpoint: "ses.tencentcloudapi.com",
      configJson: '{"region":"ap-guangzhou"}',
      credentialJson: '{"secretId":"","secretKey":""}'
    },
    local: {
      displayName: "本地日志邮件",
      senderName: "懒一夕",
      senderAddress: "noreply@example.com",
      endpoint: "",
      configJson: "{}",
      credentialJson: ""
    }
  }
};

function $(id) { return document.getElementById(id); }

function labelOf(value) {
  return displayLabels[value] || value;
}

function optionOf(value) {
  return { value: value, label: labelOf(value) };
}

function providerDefaultFor(channel) {
  return paymentProviderDefaults[channel] || "";
}

function bindProviderDefault(channelId, providerId) {
  var channel = $(channelId);
  var provider = $(providerId);
  if (!channel || !provider) return;
  channel.addEventListener("change", function () {
    provider.value = providerDefaultFor(channel.value);
  });
}

function init() {
  applyLegacyView();
  if (!titles[state.view]) state.view = "dashboard";
  if (["payment", "sms", "email", "ai", "search", "storage"].indexOf(state.channelsTab) < 0) state.channelsTab = "payment";
  if (["products", "purchasePages", "orders", "refunds", "packages"].indexOf(state.commerceTab) < 0) state.commerceTab = "products";
  if (themeOptions.indexOf(state.theme) < 0) state.theme = "dark";
  if (accentOptions.indexOf(state.accent) < 0) state.accent = "atelier";
  applyTheme();
  $("loginForm").addEventListener("submit", login);
  $("logoutBtn").addEventListener("click", logout);
  $("refreshBtn").addEventListener("click", renderCurrent);
  $("themeToggleBtn").addEventListener("click", toggleTheme);
  $("menuTrigger").addEventListener("click", function () { setMobileNav(!document.body.classList.contains("nav-open")); });
  $("sidebarScrim").addEventListener("click", function () {
    closeMobileNav();
    $("menuTrigger").focus();
  });
  window.matchMedia("(min-width: 1025px)").addEventListener("change", closeMobileNav);
  var topbarTools = $("topbarTools");
  var compactTopbar = window.matchMedia("(max-width: 760px)");
  function syncTopbarTools() { topbarTools.open = !compactTopbar.matches; }
  syncTopbarTools();
  compactTopbar.addEventListener("change", syncTopbarTools);
  document.addEventListener("click", function (event) {
    if (compactTopbar.matches && !topbarTools.contains(event.target)) topbarTools.open = false;
  });
  $("accentSelect").addEventListener("change", function () { setAccent($("accentSelect").value); });
  $("accentSelect").value = state.accent;
  $("modalCloseBtn").addEventListener("click", closeModal);
  $("modalMask").addEventListener("click", function (e) {
    if (e.target === $("modalMask")) closeModal();
  });
  document.addEventListener("click", handleDocumentClick);
  document.addEventListener("contextmenu", handleDocumentContextMenu);
  document.addEventListener("keydown", function (e) {
    if ((e.key === "Enter" || e.key === " ") && e.target.matches("tr[data-row-actions]") && !e.repeat) {
      e.preventDefault();
      e.target.click();
    }
    if (e.key === "Escape" && document.body.classList.contains("nav-open")) {
      closeMobileNav();
      $("menuTrigger").focus();
      return;
    }
    if (e.key === "Escape" && compactTopbar.matches && topbarTools.open) {
      topbarTools.open = false;
      topbarTools.querySelector("summary").focus();
      return;
    }
    if (e.key === "Escape") closeRowMenu();
    if (e.key === "Escape") closeModal();
  });
  Array.prototype.forEach.call(document.querySelectorAll(".nav"), function (btn) {
    btn.addEventListener("click", function () { switchView(btn.dataset.view); });
  });
  if (!state.token) return showLogin();
  api("/admin/api/auth/me").then(showApp).catch(function (err) {
    logout();
    $("loginError").textContent = err.message;
  });
}

function handleDocumentClick(event) {
  var menu = $("rowContextMenu");
  if (menu && !event.target.closest("#rowContextMenu")) {
    closeRowMenu();
  }
  var row = event.target.closest("tr[data-row-actions]");
  if (!row || event.target.closest("button,a,input,select,textarea,label")) return;
  var selection = window.getSelection();
  if (selection && !selection.isCollapsed && selection.containsNode(row, true)) return;
  var first = rowActions(row)[0];
  if (first && first.onclick) {
    event.preventDefault();
    runInlineAction(first.onclick);
  }
}

function handleDocumentContextMenu(event) {
  var row = event.target.closest("tr[data-row-actions]");
  if (!row) return;
  var actions = rowActions(row);
  if (!actions.length) return;
  event.preventDefault();
  showRowMenu(event.clientX, event.clientY, actions);
}

function rowActions(row) {
  var html = row.getAttribute("data-row-actions") || "";
  if (!html) return [];
  var holder = document.createElement("div");
  holder.innerHTML = html;
  return Array.prototype.map.call(holder.querySelectorAll("button,a"), function (el) {
    return {
      label: (el.textContent || "").trim() || el.getAttribute("title") || "操作",
      onclick: el.getAttribute("onclick") || "",
      danger: el.classList.contains("danger")
    };
  }).filter(function (item) { return !!item.onclick; });
}

function showRowMenu(x, y, actions) {
  closeRowMenu();
  var menu = document.createElement("div");
  menu.id = "rowContextMenu";
  menu.className = "row-context-menu";
  menu.innerHTML = actions.map(function (action, index) {
    return '<button type="button" class="' + (action.danger ? "danger" : "") + '" data-index="' + index + '">' +
      escapeHtml(action.label) + '</button>';
  }).join("");
  document.body.appendChild(menu);
  menu.addEventListener("click", function (event) {
    var btn = event.target.closest("button[data-index]");
    if (!btn) return;
    var action = actions[Number(btn.getAttribute("data-index"))];
    closeRowMenu();
    if (action && action.onclick) runInlineAction(action.onclick);
  });
  var rect = menu.getBoundingClientRect();
  var left = Math.min(x, window.innerWidth - rect.width - 8);
  var top = Math.min(y, window.innerHeight - rect.height - 8);
  menu.style.left = Math.max(8, left) + "px";
  menu.style.top = Math.max(8, top) + "px";
}

function closeRowMenu() {
  var menu = $("rowContextMenu");
  if (menu) menu.remove();
}

function runInlineAction(code) {
  try {
    Function('"use strict";' + code)();
  } catch (err) {
    toast(err.message || "操作失败");
  }
}

function applyLegacyView() {
  var legacyChannels = { paymentConfigs: "payment" };
  var legacyCommerce = { packages: "packages", orders: "orders", refunds: "refunds" };
  if (legacyChannels[state.view]) {
    state.channelsTab = legacyChannels[state.view];
    state.view = "channels";
  }
  if (legacyCommerce[state.view]) {
    state.commerceTab = legacyCommerce[state.view];
    state.view = "commerce";
  }
}

function applyTheme() {
  document.documentElement.setAttribute("data-theme", state.theme);
  document.documentElement.setAttribute("data-accent", state.accent);
  localStorage.setItem("lph_theme", state.theme);
  localStorage.setItem("lph_accent", state.accent);
  var metaTheme = document.querySelector('meta[name="theme-color"]');
  if (metaTheme) metaTheme.setAttribute("content", state.theme === "dark" ? "#18211e" : "#f7f8f5");
  var btn = $("themeToggleBtn");
  if (btn) {
    btn.title = state.theme === "dark" ? "切换浅色" : "切换深色";
    btn.setAttribute("aria-pressed", state.theme === "dark" ? "true" : "false");
  }
}

function toggleTheme() {
  state.theme = state.theme === "dark" ? "light" : "dark";
  applyTheme();
}

function setAccent(accent) {
  state.accent = accentOptions.indexOf(accent) >= 0 ? accent : "atelier";
  applyTheme();
}

function api(path, options) {
  options = options || {};
  var headers = {};
  var key;
  for (key in options.headers || {}) headers[key] = options.headers[key];
  if (options.body !== undefined && !headers["Content-Type"]) headers["Content-Type"] = "application/json";
  if (state.token) headers["Authorization"] = "Bearer " + state.token;

  function missingSaveResponse(detail) {
    return new Error(detail + "，保存结果待确认。请先刷新支付配置列表核对，再决定是否重试。");
  }

  return fetch(path, {
    method: options.method || "GET",
    headers: headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body)
  }).then(function (res) {
    return res.text().then(function (text) {
      var data = null;
      if (text) {
        try { data = JSON.parse(text); } catch (err) { data = null; }
      }
      if (res.status === 403 && data && data.data && data.data.mustChangePassword) {
        openMustChangePasswordModal((data && data.message) || "默认管理员密码必须先修改");
        throw new Error((data && data.message) || "默认管理员密码必须先修改");
      }
      if (isAuthExpired(res.status, data)) {
        var authMessage = (data && data.message) || "登录已过期，请重新登录";
        handleAuthExpired(authMessage);
        throw new Error(authMessage);
      }
      if (!res.ok) {
        if (options.requirePaymentSaveResponse && !(data && data.message)) {
          throw missingSaveResponse("服务器返回 HTTP " + res.status);
        }
        var message = (data && data.message) || text || ("HTTP " + res.status);
        throw new Error(message);
      }
      if (data && typeof data.code !== "undefined") {
        if (data.code !== 0) throw new Error(data.message || "请求失败");
        if (options.requirePaymentSaveResponse && !(data.data && data.data.id != null)) {
          throw missingSaveResponse("服务器返回的保存结果缺少配置 ID");
        }
        return data.data;
      }
      if (options.requirePaymentSaveResponse) {
        throw missingSaveResponse("服务器返回的保存结果格式异常（HTTP " + res.status + "）");
      }
      return data;
    }, function (err) {
      if (options.requirePaymentSaveResponse) {
        throw missingSaveResponse("未能读取完整的服务器响应（HTTP " + res.status + "）");
      }
      throw err;
    });
  }, function (err) {
    if (options.requirePaymentSaveResponse) throw missingSaveResponse("未收到服务器响应");
    throw err;
  });
}

function isAuthExpired(status, data) {
  return status === 401 || (data && Number(data.code) === 401);
}

function handleAuthExpired(message) {
  if (!state.token && $("loginView") && !$("loginView").classList.contains("hidden")) {
    $("loginError").textContent = message || "登录已过期，请重新登录";
    return;
  }
  localStorage.removeItem("lph_token");
  state.token = "";
  closeModal();
  showLogin();
  $("password").value = "";
  $("loginError").textContent = message || "登录已过期，请重新登录";
}

function queryString(params) {
  var qs = [];
  var key;
  for (key in params || {}) {
    if (params[key] !== null && params[key] !== undefined && params[key] !== "") {
      qs.push(encodeURIComponent(key) + "=" + encodeURIComponent(params[key]));
    }
  }
  return qs.length ? "?" + qs.join("&") : "";
}

function exportCsv(path, filename) {
  if (!state.exportConfirmed) {
    openRiskConfirm("确认导出数据", "导出可能包含业务敏感数据，请确认用途合规。", "确认导出", function () {
      state.exportConfirmed = true;
      closeModal();
      exportCsv(path, filename);
      state.exportConfirmed = false;
    }, { reasonRequired: false });
    return;
  }
  var headers = {};
  if (state.token) headers["Authorization"] = "Bearer " + state.token;
  fetch(path, { headers: headers }).then(function (res) {
    if (res.status === 401) {
      return res.text().then(function (text) {
        var data = null;
        if (text) {
          try { data = JSON.parse(text); } catch (err) { data = null; }
        }
        var message = (data && data.message) || "登录已过期，请重新登录";
        handleAuthExpired(message);
        throw new Error(message);
      });
    }
    if (!res.ok) {
      return res.text().then(function (text) { throw new Error(text || ("HTTP " + res.status)); });
    }
    return res.blob();
  }).then(function (blob) {
    var url = URL.createObjectURL(blob);
    var link = document.createElement("a");
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    window.setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
    toast("导出已开始");
  }).catch(function (err) { toast(err.message); });
}

function toast(message) {
  var el = $("toast");
  el.textContent = message;
  el.classList.remove("hidden");
  window.clearTimeout(state.toastTimer);
  state.toastTimer = window.setTimeout(function () { el.classList.add("hidden"); }, 2400);
}

function escapeHtml(value) {
  if (value === null || value === undefined) return "";
  return String(value).replace(/[&<>"']/g, function (c) {
    return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#039;" }[c];
  });
}

function formatValue(value) {
  if (value === null || value === undefined || value === "") return "-";
  if (typeof value === "boolean") return value ? "是" : "否";
  if (isIsoDateTime(value)) return escapeHtml(formatDateTime(value));
  return escapeHtml(labelOf(value));
}

function isIsoDateTime(value) {
  return typeof value === "string" && /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(value);
}

function formatDateTime(value) {
  if (!value) return "-";
  return String(value).replace("T", " ").slice(0, 16);
}

function formatDuration(seconds) {
  if (seconds === null || seconds === undefined || seconds === "") return "-";
  var total = Math.max(0, Math.round(Number(seconds) || 0));
  if (total < 60) return total + " 秒";
  var minutes = Math.floor(total / 60);
  var remainSeconds = total % 60;
  if (minutes < 60) return remainSeconds ? minutes + " 分 " + remainSeconds + " 秒" : minutes + " 分";
  var hours = Math.floor(minutes / 60);
  var remainMinutes = minutes % 60;
  return remainMinutes ? hours + " 小时 " + remainMinutes + " 分" : hours + " 小时";
}

function formatMoney(cents) {
  if (cents === null || cents === undefined || cents === "") return "-";
  return (Number(cents) / 100).toFixed(2);
}

function centsFromYuanInput(value) {
  if (value === null || value === undefined || value === "") return null;
  return Math.round(Number(value) * 100);
}

function yuanInputFromCents(value) {
  if (value === null || value === undefined || value === "") return "";
  return (Number(value) / 100).toFixed(2);
}

function badge(value) {

  var text = escapeHtml(labelOf(value));
  var cls = "badge";
  if (["ENABLED", "ACTIVE", "PAID", "SUCCESS"].indexOf(value) >= 0) cls += " ok";
  if (["PENDING", "PARTIAL_REFUNDED", "RECEIVED"].indexOf(value) >= 0) cls += " warn";
  if (["DISABLED", "CANCELLED", "FAILED", "REFUNDED"].indexOf(value) >= 0) cls += " bad";
  return '<span class="' + cls + '">' + text + '</span>';
}

function formatBytes(bytes) {
  var value = Number(bytes || 0);
  var units = ["B", "KB", "MB", "GB", "TB"];
  var i = 0;
  while (value >= 1024 && i < units.length - 1) {
    value = value / 1024;
    i += 1;
  }
  return (i === 0 ? String(value) : value.toFixed(value >= 10 ? 1 : 2)) + " " + units[i];
}

function parseJsonObject(text) {
  if (!text) return {};
  try {
    var obj = JSON.parse(text);
    return obj && typeof obj === "object" && !(obj instanceof Array) ? obj : {};
  } catch (e) {
    return {};
  }
}

function mergeJsonText(baseText, patch) {
  var obj = parseJsonObject(baseText);
  var key;
  for (key in patch || {}) {
    if (patch[key] !== null && patch[key] !== undefined && patch[key] !== "") obj[key] = patch[key];
  }
  return JSON.stringify(obj);
}

function paymentConfigBody(prefix, includeCredential, editedSandbox) {
  var channelField = $(prefix + "Channel");
  var channel = channelField.value;
  var draft = channelField.paymentConfigDraft;
  var configPatch = parseJsonObject(draft.configJson);
  var credentialPatch = parseJsonObject(draft.credentialJson);
  if (channel === "ALIPAY") {
    configPatch.sandbox = $(prefix + "Sandbox").checked;
    configPatch.shopMobileWebEnabled = $(prefix + "ShopMobileWeb").checked;
    applyEnvPatch(configPatch, credentialPatch, prefix, editedSandbox === undefined ? configPatch.sandbox : editedSandbox);
  } else if (channel === "WECHAT") {
    configPatch.merchantSerialNo = $(prefix + "SerialNo").value;
    credentialPatch.apiV3Key = $(prefix + "ApiV3Key").value.trim();
    credentialPatch.merchantPrivateKey = $(prefix + "PrivateKey").value.trim();
  } else {
    configPatch.gatewayUrl = $(prefix + "GatewayUrl").value;
    credentialPatch.apiKey = $(prefix + "ApiKey").value.trim();
    credentialPatch.signSecret = $(prefix + "SignSecret").value.trim();
  }
  if (channel !== "ALIPAY") configPatch.defaultPayMode = $(prefix + "DefaultPayMode").value;
  var body = {
    providerCode: $(prefix + "Provider").value,
    merchantId: $(prefix + "Merchant").value,
    channelAppId: channel === "ALIPAY" ? draft.channelAppId : $(prefix + "ChannelApp").value,
    notifyUrl: channel === "ALIPAY" ? draft.notifyUrl : $(prefix + "Notify").value,
    configJson: JSON.stringify(configPatch)
  };
  Object.keys(credentialPatch).forEach(function (key) {
    if (!credentialPatch[key]) delete credentialPatch[key];
  });
  if (includeCredential || Object.keys(credentialPatch).length) {
    body.credentialJson = JSON.stringify(credentialPatch);
  } else {
    body.credentialJson = "";
  }
  return body;
}

function paymentNotifyTemplate(channel) {
  return "${domain}/api/payment/notify/" + channel;
}

function paymentReturnTemplate() {
  return "${domain}/pay.html";
}

function alipayGatewayDefault(sandbox) {
  return sandbox ? "https://openapi-sandbox.dl.alipaydev.com/gateway.do" : "https://openapi.alipay.com/gateway.do";
}

function pageContent(data) {
  if (!data) return [];
  if (data.content && data.content instanceof Array) return data.content;
  if (data instanceof Array) return data;
  return [];
}

function pageMeta(data) {
  if (!data || typeof data.totalElements === "undefined") return null;
  return {
    page: data.number || 0,
    size: data.size || 20,
    totalPages: data.totalPages || 1,
    totalElements: data.totalElements || 0
  };
}

function table(columns, rows) {
  var actionColumnIndex = columns.findIndex(function (c) { return c.title === "操作"; });
  var visibleColumns = columns.filter(function (c, index) { return index !== actionColumnIndex; });
  var head = visibleColumns.map(function (c) { return "<th>" + c.title + "</th>"; }).join("");
  var body = rows.map(function (row) {
    var actionsHtml = actionColumnIndex >= 0 ? renderCell(columns[actionColumnIndex], row) : "";
    var actionsAttr = actionsHtml ? ' tabindex="0" data-row-actions="' + escapeAttr(actionsHtml) + '"' : "";
    return "<tr" + actionsAttr + ">" + visibleColumns.map(function (c) {
      var val = typeof c.render === "function" ? c.render(row) : formatValue(row[c.key]);
      return "<td>" + val + "</td>";
    }).join("") + "</tr>";
  }).join("");
  var tableClass = actionColumnIndex >= 0 ? " data-table interactive-table" : "data-table";
  return '<div class="table-wrap"><table class="' + tableClass + '"><thead><tr>' + head + "</tr></thead><tbody>" +
    (body || '<tr><td class="empty-cell" colspan="' + Math.max(visibleColumns.length, 1) + '">暂无数据</td></tr>') +
    "</tbody></table></div>";
}

function renderCell(column, row) {
  return typeof column.render === "function" ? column.render(row) : formatValue(row[column.key]);
}

function escapeAttr(value) {
  return escapeHtml(value).replace(/"/g, "&quot;");
}

function renderPager(view, meta, reloadFn) {
  if (!meta) return "";
  var prevDisabled = meta.page <= 0 ? " disabled" : "";
  var nextDisabled = meta.page >= meta.totalPages - 1 ? " disabled" : "";
  return '<div class="pager">' +
    '<div class="meta">共 ' + meta.totalElements + ' 条，当前第 ' + (meta.page + 1) + ' / ' + meta.totalPages + ' 页</div>' +
    '<div class="actions">' +
    '<button class="secondary small" ' + prevDisabled + ' onclick="' + reloadFn + '(' + (meta.page - 1) + ')">上一页</button>' +
    '<button class="secondary small" ' + nextDisabled + ' onclick="' + reloadFn + '(' + (meta.page + 1) + ')">下一页</button>' +
    '</div></div>';
}

function panel(title, body, extraClass) {
  return '<div class="panel ' + (extraClass || "") + '">' +
    (title ? '<div class="panel-title"><span>' + title + '</span></div>' : '') + body + '</div>';
}

function fieldClass(id, extraClass) {
  var safeId = String(id || "").replace(/[^a-zA-Z0-9_-]/g, "-");
  return "field field-" + safeId + (extraClass ? " " + extraClass : "");
}

function normalizeFieldMeta(metaOrType) {
  if (!metaOrType) return { required: true, type: "text", showBadge: true, placeholder: "" };
  if (typeof metaOrType === "string") return { required: true, type: metaOrType, showBadge: true, placeholder: "" };
  return {
    required: metaOrType.required !== false,
    conditional: !!metaOrType.conditional,
    hint: metaOrType.hint || "",
    tooltip: metaOrType.tooltip || "",
    type: metaOrType.type || "text",
    step: metaOrType.step || "",
    showBadge: metaOrType.showBadge !== false,
    placeholder: metaOrType.placeholder || ""
  };
}

function fieldLabel(label, meta) {
  var tooltip = meta.tooltip ? ' title="' + escapeAttr(meta.tooltip) + '"' : '';
  var html = '<span class="field-label"><span class="field-label-text"' + tooltip + '>' + label;
  if (meta.showBadge && (meta.required || meta.conditional)) {
    html += '<span class="field-required-mark" aria-hidden="true">*</span>';
  }
  html += '</span></span>';
  if (meta.hint) html += '<span class="field-hint">' + escapeHtml(meta.hint) + '</span>';
  return html;
}

function input(id, label, value, metaOrType) {
  var meta = normalizeFieldMeta(metaOrType);
  return '<label class="' + fieldClass(id) + '">' + fieldLabel(label, meta) + '<input id="' + id + '" type="' + meta.type + '"' + (meta.step ? ' step="' + escapeAttr(meta.step) + '"' : '') + ' value="' + escapeHtml(value || "") + '"></label>';
}

function fieldIconLink(link, label) {
  if (!link) return "";
  var description = escapeAttr((label || "打开官网") + "（新窗口）");
  return '<a class="field-link icon-only" href="' + escapeAttr(link) + '" target="_blank" rel="noopener noreferrer" title="' +
    description + '" aria-label="' + description + '">↗</a>';
}

function inputWithLink(id, label, value, link, linkLabel, metaOrType) {
  var meta = normalizeFieldMeta(metaOrType);
  var extra = fieldIconLink(link, linkLabel);
  return '<label class="' + fieldClass(id) + '"><span class="field-label"><span class="field-label-text">' + label + (meta.showBadge && (meta.required || meta.conditional) ? '<span class="field-required-mark" aria-hidden="true">*</span>' : '') + '</span>' + extra + '</span>' + (meta.hint ? '<span class="field-hint">' + escapeHtml(meta.hint) + '</span>' : '') + '<input id="' + id + '" type="' + meta.type + '" value="' + escapeHtml(value || '') + '"></label>';
}

function textareaWithLink(id, label, value, link, linkLabel, meta) {
  meta = normalizeFieldMeta(meta);
  var extra = fieldIconLink(link, linkLabel);
  return '<label class="' + fieldClass(id, "textarea-field") + '"><span class="field-label"><span class="field-label-text">' + label + (meta.showBadge && (meta.required || meta.conditional) ? '<span class="field-required-mark" aria-hidden="true">*</span>' : '') + '</span>' + extra + '</span>' + (meta.hint ? '<span class="field-hint">' + escapeHtml(meta.hint) + '</span>' : '') + '<textarea id="' + id + '">' + escapeHtml(value || '') + '</textarea></label>';
}

function envValue(normal, sandboxKey, prodKey, fallbackKey, sandbox) {
  return sandbox ? (normal[sandboxKey] || normal[fallbackKey] || '') : (normal[prodKey] || normal[fallbackKey] || '');
}

function envCredentialValue(credential, sandboxKey, prodKey, fallbackKey, sandbox) {
  return sandbox ? (credential[sandboxKey] || credential[fallbackKey] || '') : (credential[prodKey] || credential[fallbackKey] || '');
}

function envTitle(sandbox) {
  return sandbox ? '当前编辑：沙箱配置' : '当前编辑：正式配置';
}

function envPrefix(sandbox) {
  return sandbox ? 'Sandbox' : 'Prod';
}

function currentAlipayLink(links, sandbox, key) {
  if (key === 'app') return sandbox ? links.sandbox : links.appId;
  return links[key];
}

function pickCurrent(name, sandboxValue, prodValue, sandbox) {
  return sandbox ? sandboxValue : prodValue;
}

function fieldLink(url, text) { return url ? '<a class="field-link" href="' + escapeHtml(url) + '" target="_blank" rel="noopener">' + escapeHtml(text) + '</a>' : ''; }

function alipayQuickLinksRow() { var l=alipayOpenLinks(); return '<div class="field-links-row">' + fieldLink(l.sandbox,'沙箱') + fieldLink(l.appId,'应用') + fieldLink(l.key,'密钥') + fieldLink(l.pid,'账号') + '</div>'; }

function noteBlock(text) { return '<div class="field-note">' + escapeHtml(text) + '</div>'; }

function sectionTitle(title) {
  return '<div class="field-section">' + escapeHtml(title) + '</div>';
}

function textarea(id, label, value, meta) {
  meta = normalizeFieldMeta(meta);
  return '<label class="' + fieldClass(id, "textarea-field") + '">' + fieldLabel(label, meta) + '<textarea id="' + id + '">' + escapeHtml(value || "") + '</textarea></label>';
}

function pageContent(data) {
  if (!data) return [];
  if (data.content && data.content instanceof Array) return data.content;
  if (data instanceof Array) return data;
  return [];
}

function smsProviderVisibility(providerCode) {
  var provider = String(providerCode || "").toLowerCase();
  return {
    isAliyun: provider === "aliyun" || provider === "aliyun-sms",
    isTencent: provider === "tencent" || provider === "tencent-sms"
  };
}

function scopedInput(id, label, value, visible, metaOrType) {
  var meta = normalizeFieldMeta(metaOrType);
  return '<label class="' + fieldClass(id, visible ? "" : "hidden") + '">' + fieldLabel(label, meta) + '<input id="' + id + '" type="' + meta.type + '" value="' + escapeHtml(value || "") + '"></label>';
}

function providerDocLinks(providerCode) {
  var key = String(providerCode || "").toLowerCase();
  return {
    smsHome: key === "aliyun" ? "https://dysms.console.aliyun.com/" : (key === "tencent" ? "https://console.cloud.tencent.com/smsv2" : ""),
    smsAccess: key === "aliyun" ? "https://ram.console.aliyun.com/manage/ak" : (key === "tencent" ? "https://console.cloud.tencent.com/cam/capi" : ""),
    smsTemplate: key === "aliyun" ? "https://dysms.console.aliyun.com/domestic/text/template" : (key === "tencent" ? "https://console.cloud.tencent.com/smsv2/csms-template" : "")
  };
}

function scopedInputWithLink(id, label, value, visible, link, metaOrType) {
  var meta = normalizeFieldMeta(metaOrType);
  return '<label class="' + fieldClass(id, visible ? "" : "hidden") + '"><span class="field-label"><span class="field-label-text">' + label + (meta.showBadge && (meta.required || meta.conditional) ? '<span class="field-required-mark" aria-hidden="true">*</span>' : '') + '</span>' + fieldIconLink(link) + '</span>' + (meta.hint ? '<span class="field-hint">' + escapeHtml(meta.hint) + '</span>' : '') + '<input id="' + id + '" type="' + meta.type + '" value="' + escapeHtml(value || "") + '"></label>';
}

function renderSmsConfigFields(prefix, item, providerCode, mode) {
  var visibility = smsProviderVisibility(providerCode);
  var editing = mode === "edit";
  var links = providerDocLinks(providerCode);
  return scopedInputWithLink(prefix + "TemplateCode", "模板编码", item.templateCode, visibility.isAliyun, links.smsTemplate, { required: visibility.isAliyun, conditional: !visibility.isAliyun, hint: visibility.isAliyun ? "阿里云发送必填；也可通过测试发送时单独传入" : "按通道需要填写" }) +
    scopedInputWithLink(prefix + "AccessKeyId", "AccessKey ID", item.accessKeyId, visibility.isAliyun, links.smsAccess, { required: visibility.isAliyun, conditional: !visibility.isAliyun }) +
    scopedInputWithLink(prefix + "AccessKeySecret", "AccessKey Secret", item.accessKeySecret, visibility.isAliyun, links.smsAccess, { required: visibility.isAliyun && !editing, conditional: !visibility.isAliyun, type: "password" }) +
    scopedInputWithLink(prefix + "SecretId", "SecretId", item.secretId, visibility.isTencent, links.smsAccess, { required: visibility.isTencent, conditional: !visibility.isTencent }) +
    scopedInputWithLink(prefix + "SecretKey", "SecretKey", item.secretKey, visibility.isTencent, links.smsAccess, { required: visibility.isTencent && !editing, conditional: !visibility.isTencent, type: "password" }) +
    scopedInputWithLink(prefix + "SdkAppId", "SDK App ID", item.sdkAppId, visibility.isTencent, links.smsHome, { required: visibility.isTencent, conditional: !visibility.isTencent }) +
    scopedInputWithLink(prefix + "Region", "地域", item.region, visibility.isTencent || visibility.isAliyun, links.smsHome, { required: false, conditional: !(visibility.isTencent || visibility.isAliyun), hint: visibility.isTencent ? "腾讯云可选，如 ap-guangzhou" : (visibility.isAliyun ? "阿里云可选，如 cn-hangzhou" : "按平台需要填写") });
}

function sectionTitle(title) {
  return '<div class="field-section">' + escapeHtml(title) + '</div>';
}

function envField(name, sandboxKey, prodKey) {
  return { sandbox: sandboxKey, prod: prodKey, name: name };
}

function pickEnvValue(normal, sandboxKey, prodKey, fallbackKey) {
  return {
    sandbox: normal[sandboxKey] || normal[fallbackKey] || '',
    prod: normal[prodKey] || normal[fallbackKey] || ''
  };
}

function pickEnvCredential(credential, sandboxKey, prodKey, fallbackKey) {
  return {
    sandbox: credential[sandboxKey] || credential[fallbackKey] || '',
    prod: credential[prodKey] || credential[fallbackKey] || ''
  };
}

function alipayOpenLinks() {
  return {
    pid: 'https://open.alipay.com/develop/manage/account',
    appId: 'https://open.alipay.com/develop/manage/app',
    key: 'https://open.alipay.com/develop/manage/appInfo',
    sandbox: 'https://openhome.alipay.com/platform/appDaily.htm'
  };
}

function renderEnvPairFields(prefix, title, sandboxField, prodField, link, linkLabel, widget, meta) {
  var render = widget === 'textarea' ? textareaWithLink : inputWithLink;
  return sectionTitle(title) +
    render(prefix + 'Sandbox' + sandboxField.name, '沙箱' + sandboxField.name, sandboxField.sandbox, link, linkLabel, meta) +
    render(prefix + 'Prod' + prodField.name, '正式' + prodField.name, prodField.prod, link, linkLabel, meta);
}

function readEnvPair(prefix, name) {
  return {
    sandbox: ($(prefix + 'Sandbox' + name) || { value: '' }).value,
    prod: ($(prefix + 'Prod' + name) || { value: '' }).value
  };
}

function applyEnvPatch(configPatch, credentialPatch, prefix, sandbox) {
  var tag = sandbox ? 'sandbox' : 'prod';
  configPatch[tag + 'DefaultPayMode'] = $(prefix + 'DefaultPayMode').value;
  configPatch[tag + 'AppId'] = $(prefix + 'EnvAppId').value;
  configPatch[tag + 'GatewayUrl'] = $(prefix + 'EnvGatewayUrl').value;
  configPatch[tag + 'NotifyUrl'] = $(prefix + 'EnvNotifyUrl').value;
  configPatch[tag + 'ReturnUrl'] = $(prefix + 'EnvReturnUrl').value;
  configPatch[tag + 'SignType'] = $(prefix + 'EnvSignType').value;
  credentialPatch[tag + 'MerchantPrivateKey'] = $(prefix + 'EnvPrivateKey').value.trim();
  credentialPatch[tag + 'AlipayPublicKey'] = $(prefix + 'EnvAlipayPublicKey').value.trim();
}

function alipayConfigHint() {
  return '沙箱和正式环境各自独立配置，打开沙箱模式时自动切到沙箱那套。';
}

function removeLegacyAlipayFallbacks(obj) {
  delete obj.gatewayUrl; delete obj.returnUrl; delete obj.signType;
  delete obj.merchantPrivateKey; delete obj.alipayPublicKey;
}

function fieldLinkStyleNote() { return ''; }

function fieldLabelWithLink(label, meta, link, linkLabel) { return ''; }

function fieldSectionSeparator() { return ''; }

function fieldEnvTitle() { return ''; }

function paymentDocLink(channel) { return channel === 'ALIPAY' ? 'https://opendocs.alipay.com/open/291' : (channel === 'WECHAT' ? 'https://pay.weixin.qq.com/doc/v3/' : ''); }

function providerManageLink(channel) { return channel === 'ALIPAY' ? 'https://open.alipay.com/' : (channel === 'WECHAT' ? 'https://pay.weixin.qq.com/' : ''); }

function fieldLink(url, text) { return url ? '<a class="field-link" href="' + escapeHtml(url) + '" target="_blank" rel="noopener">' + escapeHtml(text) + '</a>' : ''; }

function alipayQuickLinksRow() { var l=alipayOpenLinks(); return '<div class="field-links-row">' + fieldLink(l.sandbox,'沙箱账号') + fieldLink(l.appId,'应用列表') + fieldLink(l.key,'密钥管理') + fieldLink(l.pid,'账号信息') + '</div>'; }

function noteBlock(text) { return '<div class="field-note">' + escapeHtml(text) + '</div>'; }

function hiddenNoop() { return ''; }

function helperNoop() { return ''; }

function placeholderNoop() { return ''; }

function spacerNoop() { return ''; }

function sectionNoop() { return ''; }

function textNoop() { return ''; }

function valueNoop() { return ''; }

function labelNoop() { return ''; }

function metaNoop() { return ''; }

function actionNoop() { return ''; }

function itemNoop() { return ''; }

function rowNoop() { return ''; }

function colNoop() { return ''; }

function envNoop() { return ''; }

function linkNoop() { return ''; }

function widgetNoop() { return ''; }

function modeNoop() { return ''; }

function appNoop() { return ''; }

function configNoop() { return ''; }

function credentialNoop() { return ''; }

function channelNoop() { return ''; }

function notifyNoop() { return ''; }

function returnNoop() { return ''; }

function signNoop() { return ''; }

function keyNoop() { return ''; }

function gatewayNoop() { return ''; }

function titleNoop() { return ''; }

function sandboxNoop() { return ''; }

function prodNoop() { return ''; }

function endNoop() { return ''; }

function moreNoop() { return ''; }

function miscNoop() { return ''; }

function extraNoop() { return ''; }

function tailNoop() { return ''; }

function finalNoop() { return ''; }

function noop(){return ''}

function textarea(id, label, value, meta) {
  meta = normalizeFieldMeta(meta);
  return '<label class="' + fieldClass(id, "textarea-field") + '">' + fieldLabel(label, meta) + '<textarea id="' + id + '">' + escapeHtml(value || "") + '</textarea></label>';
}

function pageContent(data) {
  if (!data) return [];
  if (data.content && data.content instanceof Array) return data.content;
  if (data instanceof Array) return data;
  return [];
}

function smsProviderVisibility(providerCode) {
  var provider = String(providerCode || "").toLowerCase();
  return {
    isAliyun: provider === "aliyun" || provider === "aliyun-sms",
    isTencent: provider === "tencent" || provider === "tencent-sms"
  };
}

function scopedInput(id, label, value, visible, metaOrType) {
  var meta = normalizeFieldMeta(metaOrType);
  return '<label class="' + fieldClass(id, visible ? "" : "hidden") + '">' + fieldLabel(label, meta) + '<input id="' + id + '" type="' + meta.type + '" value="' + escapeHtml(value || "") + '"></label>';
}

function renderSmsConfigFields(prefix, item, providerCode, mode) {
  var visibility = smsProviderVisibility(providerCode);
  var editing = mode === "edit";
  return scopedInput(prefix + "TemplateCode", "模板编码", item.templateCode, visibility.isAliyun, { required: visibility.isAliyun, conditional: !visibility.isAliyun, hint: visibility.isAliyun ? "阿里云发送必填；也可通过测试发送时单独传入" : "按通道需要填写" }) +
    scopedInput(prefix + "AccessKeyId", "AccessKey ID", item.accessKeyId, visibility.isAliyun, { required: visibility.isAliyun, conditional: !visibility.isAliyun }) +
    scopedInput(prefix + "AccessKeySecret", "AccessKey Secret", item.accessKeySecret, visibility.isAliyun, { required: visibility.isAliyun && !editing, conditional: !visibility.isAliyun, type: "password" }) +
    scopedInput(prefix + "SecretId", "SecretId", item.secretId, visibility.isTencent, { required: visibility.isTencent, conditional: !visibility.isTencent }) +
    scopedInput(prefix + "SecretKey", "SecretKey", item.secretKey, visibility.isTencent, { required: visibility.isTencent && !editing, conditional: !visibility.isTencent, type: "password" }) +
    scopedInput(prefix + "SdkAppId", "SDK App ID", item.sdkAppId, visibility.isTencent, { required: visibility.isTencent, conditional: !visibility.isTencent }) +
    scopedInput(prefix + "Region", "地域", item.region, visibility.isTencent || visibility.isAliyun, { required: false, conditional: !(visibility.isTencent || visibility.isAliyun), hint: visibility.isTencent ? "腾讯云可选，如 ap-guangzhou" : (visibility.isAliyun ? "阿里云可选，如 cn-hangzhou" : "按平台需要填写") });
}

function syncSmsProviderFields(prefix, providerCode) {
  var visibility = smsProviderVisibility(providerCode);
  [prefix + "TemplateCode", prefix + "AccessKeyId", prefix + "AccessKeySecret"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isAliyun);
  });
  [prefix + "SecretId", prefix + "SecretKey", prefix + "SdkAppId", prefix + "Region"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isTencent);
  });
}

function notificationExtraVisibility(type, providerCode) {
  var provider = String(providerCode || "").toLowerCase();
  return {
    isSmsAggregate: type === "SMS" && provider === "aggregate",
    isSmsTencent: type === "SMS" && provider === "tencent",
    isSmtp: type === "EMAIL" && provider === "smtp",
    isAliyunDm: type === "EMAIL" && provider === "aliyun-dm",
    isTencentSes: type === "EMAIL" && provider === "tencent-ses",
    isCloudEmail: type === "EMAIL" && provider !== "smtp" && provider !== "local"
  };
}

function renderSmsExtraFields(prefix, providerCode, config, credential, mode) {
  var visibility = notificationExtraVisibility("SMS", providerCode);
  return scopedInput(prefix + "TemplateParamKeys", "模板参数名", (config.templateParamKeys || []).join(","), visibility.isSmsTencent, { required: false, conditional: !visibility.isSmsTencent }) +
    scopedInput(prefix + "ApiKeyHeader", "API Key Header", config.apiKeyHeader || "X-API-Key", visibility.isSmsAggregate, { required: false, conditional: !visibility.isSmsAggregate }) +
    scopedInput(prefix + "SmsApiKey", mode === "edit" ? "聚合平台 API Key（留空不修改）" : "聚合平台 API Key", credential.apiKey || "", visibility.isSmsAggregate, { required: false, conditional: !visibility.isSmsAggregate, type: "password" });
}

function renderEmailExtraFields(prefix, providerCode, config, credential, mode) {
  var visibility = notificationExtraVisibility("EMAIL", providerCode);
  return scopedInput(prefix + "SmtpHost", "SMTP Host", config.host || "", visibility.isSmtp, { required: visibility.isSmtp, conditional: !visibility.isSmtp }) +
    scopedInput(prefix + "SmtpPort", "SMTP 端口", config.port || 465, visibility.isSmtp, { required: false, conditional: !visibility.isSmtp, type: "number" }) +
    scopedCheckbox(prefix + "SmtpSsl", "SSL", config.ssl !== false, visibility.isSmtp) +
    scopedCheckbox(prefix + "SmtpAuth", "SMTP Auth", config.smtpAuth !== false, visibility.isSmtp) +
    scopedInput(prefix + "SmtpUsername", "SMTP 用户名", credential.username || "", visibility.isSmtp, { required: false, conditional: !visibility.isSmtp }) +
    scopedInput(prefix + "SmtpPassword", mode === "edit" ? "SMTP 密码（留空不修改）" : "SMTP 密码", credential.password || "", visibility.isSmtp, { required: false, conditional: !visibility.isSmtp, type: "password" }) +
    scopedInput(prefix + "EmailRegion", "地域", config.region || config.regionId || "", visibility.isCloudEmail, { required: false, conditional: !visibility.isCloudEmail }) +
    scopedInput(prefix + "EmailAccountName", "发信地址/账号名", config.accountName || "", visibility.isAliyunDm, { required: false, conditional: !visibility.isAliyunDm }) +
    scopedInput(prefix + "EmailAccessKeyId", mode === "edit" ? "AccessKey ID（留空不修改）" : "AccessKey ID", credential.accessKeyId || "", visibility.isAliyunDm, { required: false, conditional: !visibility.isAliyunDm }) +
    scopedInput(prefix + "EmailAccessKeySecret", mode === "edit" ? "AccessKey Secret（留空不修改）" : "AccessKey Secret", credential.accessKeySecret || "", visibility.isAliyunDm, { required: false, conditional: !visibility.isAliyunDm, type: "password" }) +
    scopedInput(prefix + "EmailSecretId", mode === "edit" ? "SecretId（留空不修改）" : "SecretId", credential.secretId || "", visibility.isTencentSes, { required: false, conditional: !visibility.isTencentSes }) +
    scopedInput(prefix + "EmailSecretKey", mode === "edit" ? "SecretKey（留空不修改）" : "SecretKey", credential.secretKey || "", visibility.isTencentSes, { required: false, conditional: !visibility.isTencentSes, type: "password" });
}

function syncNotificationExtraFields(type, prefix, providerCode) {
  var visibility = notificationExtraVisibility(type, providerCode);
  [prefix + "TemplateParamKeys"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isSmsTencent);
  });
  [prefix + "ApiKeyHeader", prefix + "SmsApiKey"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isSmsAggregate);
  });
  [prefix + "SmtpHost", prefix + "SmtpPort", prefix + "SmtpUsername", prefix + "SmtpPassword"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isSmtp);
  });
  [prefix + "SmtpSsl", prefix + "SmtpAuth"].forEach(function (id) {
    var inputEl = $(id);
    var field = inputEl ? inputEl.closest("label") : null;
    if (field) field.classList.toggle("hidden", !visibility.isSmtp);
  });
  [prefix + "EmailRegion"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isCloudEmail);
  });
  [prefix + "EmailAccountName", prefix + "EmailAccessKeyId", prefix + "EmailAccessKeySecret"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isAliyunDm);
  });
  [prefix + "EmailSecretId", prefix + "EmailSecretKey"].forEach(function (id) {
    var field = document.querySelector('.field-' + id);
    if (field) field.classList.toggle("hidden", !visibility.isTencentSes);
  });
}

function setNotificationExtraDefaults(type, prefix, providerCode, config, credential) {
  var ids = {
    TemplateParamKeys: (config.templateParamKeys || []).join(","),
    ApiKeyHeader: config.apiKeyHeader || "X-API-Key",
    SmsApiKey: credential.apiKey || "",
    SmtpHost: config.host || "",
    SmtpPort: config.port || 465,
    SmtpUsername: credential.username || "",
    SmtpPassword: credential.password || "",
    EmailRegion: config.region || config.regionId || "",
    EmailAccountName: config.accountName || "",
    EmailAccessKeyId: credential.accessKeyId || "",
    EmailAccessKeySecret: credential.accessKeySecret || "",
    EmailSecretId: credential.secretId || "",
    EmailSecretKey: credential.secretKey || ""
  };
  Object.keys(ids).forEach(function (suffix) {
    var el = $(prefix + suffix);
    if (el) el.value = ids[suffix];
  });
  var ssl = $(prefix + "SmtpSsl");
  if (ssl) ssl.checked = config.ssl !== false;
  var auth = $(prefix + "SmtpAuth");
  if (auth) auth.checked = config.smtpAuth !== false;
}

function notificationBody(type, prefix) {
  var providerCode = $(prefix + "Provider").value;
  var body = {
    providerCode: providerCode,
    displayName: $(prefix + "Name").value,
    senderName: $(prefix + "SenderName").value,
    senderAddress: $(prefix + "SenderAddress").value,
    endpoint: $(prefix + "Endpoint").value,
    configJson: notificationConfigJson(type, prefix, providerCode),
    credentialJson: notificationCredentialJson(type, prefix, providerCode)
  };
  if (type === "SMS") {
    body.templateCode = $(prefix + "TemplateCode").value;
    body.accessKeyId = $(prefix + "AccessKeyId").value;
    body.accessKeySecret = $(prefix + "AccessKeySecret").value;
    body.secretId = $(prefix + "SecretId").value;
    body.secretKey = $(prefix + "SecretKey").value;
    body.sdkAppId = $(prefix + "SdkAppId").value;
    body.region = $(prefix + "Region").value;
  }
  return body;
}

function notificationConfigJson(type, prefix, providerCode) {
  if (type === "SMS") {
    if (String(providerCode).toLowerCase() === "tencent") {
      return JSON.stringify({ templateParamKeys: splitCsv($(prefix + "TemplateParamKeys").value) });
    }
    if (String(providerCode).toLowerCase() === "aggregate") {
      return JSON.stringify({ apiKeyHeader: $(prefix + "ApiKeyHeader").value });
    }
    return "{}";
  }
  if (String(providerCode).toLowerCase() === "smtp") {
    return JSON.stringify({
      host: $(prefix + "SmtpHost").value,
      port: $(prefix + "SmtpPort").value ? Number($(prefix + "SmtpPort").value) : 465,
      ssl: $(prefix + "SmtpSsl").checked,
      smtpAuth: $(prefix + "SmtpAuth").checked
    });
  }
  return JSON.stringify({
    region: $(prefix + "EmailRegion").value,
    accountName: $(prefix + "EmailAccountName").value
  });
}

function notificationCredentialJson(type, prefix, providerCode) {
  if (type === "SMS" && String(providerCode).toLowerCase() === "aggregate") {
    var smsApiKey = $(prefix + "SmsApiKey").value;
    return smsApiKey && smsApiKey.trim() ? JSON.stringify({ apiKey: smsApiKey }) : "";
  }
  if (type === "EMAIL") {
    if (String(providerCode).toLowerCase() === "smtp") {
      var username = $(prefix + "SmtpUsername").value;
      var password = $(prefix + "SmtpPassword").value;
      return (username || password) ? JSON.stringify({ username: username, password: password }) : "";
    }
    var accessKeyId = $(prefix + "EmailAccessKeyId").value;
    var accessKeySecret = $(prefix + "EmailAccessKeySecret").value;
    var secretId = $(prefix + "EmailSecretId").value;
    var secretKey = $(prefix + "EmailSecretKey").value;
    return (accessKeyId || accessKeySecret || secretId || secretKey)
      ? JSON.stringify({ accessKeyId: accessKeyId, accessKeySecret: accessKeySecret, secretId: secretId, secretKey: secretKey })
      : "";
  }
  return "";
}

function splitCsv(value) {
  return String(value || "").split(",").map(function (item) { return item.trim(); }).filter(Boolean);
}

function notificationDetailFields(item) {
  var fields = {
    "ID": item.id,
    "类型": item.channelType,
    "平台": item.providerCode,
    "名称": item.displayName,
    "发送名称": item.senderName,
    "发送地址": item.senderAddress,
    "服务地址": item.endpoint
  };
  if (item.channelType === "SMS") {
    fields["模板编码"] = item.templateCode;
    fields["AccessKey ID"] = item.accessKeyId;
    fields["SecretId"] = item.secretId;
    fields["SDK App ID"] = item.sdkAppId;
    fields["地域"] = item.region;
  }
  fields["敏感凭据"] = item.credentialConfigured ? "已配置" : "未配置";
  fields["状态"] = item.status;
  fields["创建时间"] = item.createdAt;
  fields["更新时间"] = item.updatedAt;
  return fields;
}

function renderNotificationEditFields(item) {
  var config = parseJsonObject(item.configJson || "{}");
  var credential = parseJsonObject(item.credentialJson || "{}");
  return '<div class="form-grid notification-config-form">' +
    select("notifyEditProvider", "平台", notificationProviderOptions(item.channelType, false), item.providerCode) +
    input("notifyEditName", "配置名称", item.displayName) +
    input("notifyEditSenderName", item.channelType === "SMS" ? "短信签名" : "发件名称", item.senderName) +
    input("notifyEditSenderAddress", item.channelType === "SMS" ? "发送签名/扩展码" : "发件邮箱", item.senderAddress, { required: false }) +
    input("notifyEditEndpoint", "服务地址", item.endpoint, { required: false }) +
    (item.channelType === "SMS" ? renderSmsConfigFields("notifyEdit", item, item.providerCode, "edit") + renderSmsExtraFields("notifyEdit", item.providerCode, config, credential, "edit") : renderEmailExtraFields("notifyEdit", item.providerCode, config, credential, "edit")) +
    '</div>';
}

function bindNotificationEditProvider(item) {
  var provider = $("notifyEditProvider");
  if (!provider) return;
  if (item.channelType === "SMS") syncSmsProviderFields("notifyEdit", provider.value);
  syncNotificationExtraFields(item.channelType, "notifyEdit", provider.value);
  provider.addEventListener("change", function () {
    if (item.channelType === "SMS") syncSmsProviderFields("notifyEdit", provider.value);
    syncNotificationExtraFields(item.channelType, "notifyEdit", provider.value);
  });
}


function select(id, label, values, value, meta) {
  meta = normalizeFieldMeta(meta);
  if (/(Filter|logTab)$/.test(String(id || ""))) meta.showBadge = false;
  var scoped = state.appScope && label === "APP" && value === state.appScope;
  var html = '<label class="' + fieldClass(id) + '">' + fieldLabel(label, meta) + '<select id="' + id + '"' + (scoped ? ' disabled' : '') + '>';
  html += values.map(function (item) {
    var selected = item.value === value ? " selected" : "";
    return '<option value="' + escapeHtml(item.value) + '"' + selected + '>' + escapeHtml(item.label) + '</option>';
  }).join("");
  html += "</select></label>";
  return html;
}

function checkbox(id, label, checked, tooltip) {
  var text = tooltip ? '<span title="' + escapeAttr(tooltip) + '">' + label + '</span>' : label;
  return '<label class="inline-check"><input id="' + id + '" type="checkbox"' + (checked ? " checked" : "") + '> ' + text + '</label>';
}

function scopedCheckbox(id, label, checked, visible) {
  return '<label class="inline-check field-' + id + (visible ? '' : ' hidden') + '"><input id="' + id + '" type="checkbox"' + (checked ? " checked" : "") + '> ' + label + '</label>';
}

function queryFilters(view) {
  return Object.assign({}, state.filtersByView[view], { appId: state.appScope });
}

function setFilters(view, filters) {
  state.filtersByView[view] = Object.assign({}, filters);
  delete state.filtersByView[view].appId;
}

function setPage(view, page) {
  state.pageByView[view] = page;
}

function currentPage(view) {
  return typeof state.pageByView[view] === "number" ? state.pageByView[view] : 0;
}

function showConsoleView(signedIn) {
  $("loginView").classList.toggle("hidden", signedIn);
  $("appView").classList.toggle("hidden", !signedIn);
  var startup = $("consoleStartup");
  if (startup) startup.classList.add("hidden");
}

function showLogin() {
  copiedGrants = null;
  state.profile = null;
  showConsoleView(false);
}

var adminRoles = [
  { value: "BACKEND_ADMIN", label: "后台管理员" },
  { value: "WEBSITE_ADMIN", label: "网站管理员" },
  { value: "SUPER_ADMIN", label: "超级管理员" }
];

function adminRoleLabel(role) {
  var item = adminRoles.find(function (entry) { return entry.value === role; });
  return item ? item.label : "未分配";
}

function isSuperAdmin() {
  return state.profile && state.profile.role === "SUPER_ADMIN";
}

var permissionSections = {
  BACKEND_ADMIN: {
    dashboard: "运行总览", apps: "应用管理", commerce: "交易中心", users: "用户账户",
    members: "会员权益", bindings: "账号绑定", devices: "设备资产", channels: "平台能力",
    callbacks: "回调记录", launches: "启动记录", adapter: "适配报告", logs: "审计日志", tools: "诊断工具"
  },
  WEBSITE_ADMIN: {
    content: "首页内容", products: "产品管理", articles: "文章管理", pages: "独立页面", media: "媒体库",
    leads: "咨询线索", redirects: "链接跳转", automation: "API Key", site: "站点设置"
  }
};
var permissionActions = {read:"查", create:"增", update:"改", delete:"删"};
var copiedGrants = null;

function canView(view) {
  return view === "admins" || isSuperAdmin() || !!state.profile?.permissions?.includes(view + ".read");
}

function allowedActions(module) {
  if (["dashboard","callbacks","launches","logs","tools"].includes(module)) return ["read"];
  if (["site","content","leads","adapter"].includes(module)) return ["read","update"];
  if (module === "bindings" || module === "users") return ["read","create","update"];
  if (module === "devices") return ["read","update","delete"];
  return Object.keys(permissionActions);
}

function permissionRole() {
  return ($("editAdminRole") || $("adminRole"))?.value;
}

function renderPermissionEditor(values) {
  var role = permissionRole(), container = $("permissionEditor");
  if (!container) return;
  if (role === "SUPER_ADMIN") {
    container.innerHTML = '<p class="muted">超级管理员拥有两个后台的全部权限，包括账号管理和配置迁移。</p>';
    return;
  }
  var grants = new Set(values || []);
  var sections = permissionSections[role];
  var actions = Object.keys(permissionActions);
  container.innerHTML =
    '<div class="toolbar"><strong>功能权限</strong>' +
    '<button type="button" class="secondary" onclick="markPermissions(true)">全选</button>' +
    '<button type="button" class="secondary" onclick="markPermissions(false)">清空</button>' +
    '<button type="button" class="secondary" onclick="copyPermissions()">复制权限</button>' +
    '<button type="button" class="secondary" onclick="pastePermissions()">粘贴权限</button></div>' +
    '<p class="muted">查看包含列表、详情和导出。勾选查看后可在导航中打开该功能。仅保存后生效。</p>' +
    '<div class="grant-grid"><strong>功能</strong>' +
    actions.map(function(action) { return '<b>' + permissionActions[action] + '</b>'; }).join("") +
    Object.keys(sections).map(function(module) {
      return '<span>' + sections[module] + '</span>' + actions.map(function(action) {
        if (!allowedActions(module).includes(action)) return '<i>—</i>';
        var grant = module + "." + action;
        return '<label><input type="checkbox" value="' + grant + '" aria-label="' + sections[module] +
          ' · ' + permissionActions[action] + '"' + (grants.has(grant) ? ' checked' : '') + '></label>';
      }).join("");
    }).join("") + '</div>' +
    (role === "WEBSITE_ADMIN" ? '<p class="muted">创建或启用 API Key 需要完整官网权限，防止通过密钥扩大权限。</p>' : "");
}

function markPermissions(checked) {
  document.querySelectorAll("#permissionEditor input").forEach(function(input) { input.checked = checked; });
}

function selectedPermissions() {
  return Array.from(document.querySelectorAll("#permissionEditor input:checked"), function(input) { return input.value; });
}

function copyPermissions() {
  copiedGrants = {role:permissionRole(), values:selectedPermissions()};
  toast("已复制权限，可粘贴到同一身份的其他账号");
}

function pastePermissions() {
  if (!copiedGrants) return toast("请先在本控制台复制权限");
  if (copiedGrants.role !== permissionRole()) return toast("请先选择相同的管理员身份");
  renderPermissionEditor(copiedGrants.values);
  toast("已粘贴权限，请核对后保存");
}

function bindPermissionEditor(values) {
  var selectRole = $("editAdminRole") || $("adminRole");
  if (!selectRole) return;
  selectRole.onchange = function() { renderPermissionEditor([]); };
  renderPermissionEditor(values);
}

function showApp(profile) {
  state.profile = profile;
  state.appScope = "";
  var appFilter = canView("apps");
  titles.admins = isSuperAdmin() ? "管理员" : "我的账号";
  document.querySelector('.nav[data-view="admins"] span').textContent = titles.admins;
  var group;
  document.querySelectorAll("#sidebar .nav, #sidebar .nav-group").forEach(function (item) {
    if (item.classList.contains("nav-group")) {
      group = item;
      group.classList.add("hidden");
    } else {
      var visible = canView(item.dataset.view);
      item.classList.toggle("hidden", !visible);
      if (group && visible) group.classList.remove("hidden");
    }
  });
  document.querySelector("#sidebar .sidebar-footer a").classList.toggle("hidden", profile.role === "BACKEND_ADMIN");
  $("appScopeSelect").classList.toggle("hidden", !appFilter);
  showConsoleView(true);
  switchView(state.view);
  if (appFilter) loadApps().catch(function (err) { toast(err.message); });
}

function login(e) {
  e.preventDefault();
  $("loginError").textContent = "";
  api("/admin/api/auth/login", {
    method: "POST",
    body: { username: $("username").value.trim(), password: $("password").value }
  }).then(function (data) {
    state.token = data.token;
    localStorage.setItem("lph_token", state.token);
    if (data.mustChangePassword) {
      openMustChangePasswordModal("当前仍使用默认管理员密码，请先修改后继续使用后台。");
      return;
    }
    showApp(data);
    if (data.defaultPasswordWarning) {
      window.alert("安全警告：当前账号仍使用初始密码，请立即前往 /console/ 的「管理员」页面修改密码。");
    }
  }).catch(function (err) {
    $("loginError").textContent = err.message;
  });
}

function logout() {
  localStorage.removeItem("lph_token");
  state.token = "";
  closeModal();
  showLogin();
}

function switchView(view) {
  if (!titles[view] || !canView(view)) view = Object.keys(titles).find(canView) || "admins";
  state.view = view;
  localStorage.setItem("lph_view", view);
  window.scrollTo(0, 0);
  $("pageTitle").textContent = titles[view];
  Array.prototype.forEach.call(document.querySelectorAll(".nav"), function (btn) {
    var active = btn.dataset.view === view;
    btn.classList.toggle("active", active);
    if (active) btn.setAttribute("aria-current", "page"); else btn.removeAttribute("aria-current");
  });
  Array.prototype.forEach.call(document.querySelectorAll(".view"), function (el) {
    el.classList.toggle("hidden", el.id !== view);
  });
  closeMobileNav();
  renderCurrent();
}

function setMobileNav(open) {
  document.body.classList.toggle("nav-open", open);
  $("menuTrigger").setAttribute("aria-expanded", String(open));
  $("menuTrigger").setAttribute("aria-label", open ? "关闭导航" : "打开导航");
  if (open) $("sidebar").querySelector(".nav.active")?.focus();
}

function closeMobileNav() {
  setMobileNav(false);
}

function renderCurrent() {
  var map = {
    dashboard: renderDashboard,
    apps: renderApps,
    channels: renderChannels,
    commerce: renderCommerce,
    users: renderUsers,
    bindings: renderBindings,
    devices: renderDevices,
    members: renderMembers,
    callbacks: renderCallbacks,
    launches: renderLaunches,
    adapter: renderAdapterReports,
    logs: renderLogs,
    admins: renderAdmins,
    tools: renderTools
  };
  if (!map[state.view]) return Promise.resolve();
  setBusy(true);
  var task;
  try {
    task = map[state.view]();
  } catch (err) {
    task = Promise.reject(err);
  }
  return Promise.resolve(task)
    .catch(function (err) { toast(err.message); })
    .then(function () { setBusy(false); });
}

function renderTabs(group, active, tabs) {
  return '<div class="tab-bar" role="tablist">' + tabs.map(function (tab) {
    var activeClass = tab.key === active ? " active" : "";
    return '<button class="tab-btn' + activeClass + '" type="button" role="tab" aria-selected="' +
      (tab.key === active ? "true" : "false") + '" onclick="' + tab.action + '(\'' + tab.key + '\')">' +
      escapeHtml(tab.label) + '</button>';
  }).join("") + '</div>';
}

function switchChannelsTab(tab) {
  state.channelsTab = tab;
  localStorage.setItem("lph_channels_tab", tab);
  renderCurrent();
}

function switchCommerceTab(tab) {
  state.commerceTab = tab;
  localStorage.setItem("lph_commerce_tab", tab);
  renderCurrent();
}

function renderChannels() {
  if (["payment", "sms", "email", "ai", "search", "storage"].indexOf(state.channelsTab) < 0) {
    state.channelsTab = "payment";
  }
  var bodyId = state.channelsTab === "payment" ? "paymentConfigs" :
    state.channelsTab === "sms" ? "smsConfigs" :
    state.channelsTab === "email" ? "emailConfigs" :
    state.channelsTab === "ai" ? "aiConfigs" :
    state.channelsTab === "storage" ? "storageConfigs" : "searchPlatforms";
  $("channels").innerHTML = renderTabs("channels", state.channelsTab, [
    { key: "payment", label: "支付配置", action: "switchChannelsTab" },
    { key: "sms", label: "短信配置", action: "switchChannelsTab" },
    { key: "email", label: "邮件配置", action: "switchChannelsTab" },
    { key: "ai", label: "AI平台", action: "switchChannelsTab" },
    { key: "search", label: "搜索平台", action: "switchChannelsTab" },
    { key: "storage", label: "存储", action: "switchChannelsTab" }
  ]) + '<div id="' + bodyId + '"></div>';
  if (state.channelsTab === "payment") return renderPaymentConfigs(currentPage("paymentConfigs"));
  if (state.channelsTab === "sms") return renderSmsConfigs(currentPage("smsConfigs"));
  if (state.channelsTab === "email") return renderEmailConfigs(currentPage("emailConfigs"));
  if (state.channelsTab === "ai") return state.showAiUsage ? renderAiUsage(currentPage("aiUsage")) : renderAiPlatforms();
  if (state.channelsTab === "storage") return renderStorageConfigs();
  return renderSearchPlatforms();
}

function renderCommerce() {
  if (["products", "purchasePages", "orders", "refunds", "packages"].indexOf(state.commerceTab) < 0) {
    state.commerceTab = "products";
  }
  var bodyId = state.commerceTab;
  $("commerce").innerHTML = renderTabs("commerce", state.commerceTab, [
    { key: "products", label: "商品", action: "switchCommerceTab" },
    { key: "purchasePages", label: "购买页", action: "switchCommerceTab" },
    { key: "orders", label: "订单", action: "switchCommerceTab" },
    { key: "refunds", label: "退款", action: "switchCommerceTab" },
    { key: "packages", label: "旧套餐", action: "switchCommerceTab" }
  ]) + '<div id="' + bodyId + '"></div>';
  if (state.commerceTab === "products") return renderProducts();
  if (state.commerceTab === "purchasePages") return renderPurchasePages();
  if (state.commerceTab === "packages") return renderPackages();
  if (state.commerceTab === "orders") return renderOrders(currentPage("orders"));
  return renderRefunds(currentPage("refunds"));
}

function setBusy(busy) {
  var refreshBtn = $("refreshBtn");
  if (refreshBtn) refreshBtn.disabled = !!busy;
  var analyticsButton = $("analyticsGenerateBtn");
  if (analyticsButton) analyticsButton.disabled = !!busy || analyticsButton.getAttribute("aria-busy") === "true";
}

function openModal(title, body, footer, extraClass) {
  $("modalMask").classList.toggle("user-profile-modal", extraClass === "user-profile");
  $("modalTitle").textContent = title;
  $("modalBody").innerHTML = body;
  $("modalFooter").innerHTML = footer || "";
  $("modalMask").classList.remove("hidden");
}

function openSubModal(title, body, footer) {
  $("subModalTitle").textContent = title;
  $("subModalBody").innerHTML = body;
  $("subModalFooter").innerHTML = footer || "";
  $("subModalMask").classList.remove("hidden");
}

function closeSubModal() {
  state.userPointHistory = null;
  state.userProfileRecords = null;
  $("subModalMask").classList.add("hidden");
  $("subModalBody").innerHTML = "";
  $("subModalFooter").innerHTML = "";
}

function closeModal() {
  $("modalMask").classList.add("hidden");
  $("modalBody").innerHTML = "";
  $("modalFooter").innerHTML = "";
}

function closeAllModals() {
  closeSubModal();
  closeModal();
}

function bindSubModalClose() {
  var btn = $("subModalCloseBtn");
  if (btn && !btn.dataset.bound) {
    btn.dataset.bound = "1";
    btn.addEventListener("click", closeSubModal);
  }
}

bindSubModalClose();

function closeSubModalToProduct(productId) {
  closeSubModal();
  openProductDetail(productId);
}

function openPlanEdit(productId, planId) {
  api("/admin/api/products/" + productId).then(function (detail) {
    var plan = findById(detail.plans, planId);
    if (!plan) throw new Error("方案不存在");
    var type = detail.product.productType;
    openSubModal("编辑方案", planForm(plan, type, plan.planCode), '<button class="danger" type="button" onclick="confirmCatalogDelete(' + productId + ',' + planId + ')">删除方案</button><button class="secondary" type="button" onclick="openPlanCopy(' + productId + ',' + planId + ')">复制方案</button>' +
      catalogStatusButton(productId, planId, plan.status) +
      '<button class="secondary" type="button" onclick="closeSubModal()">取消</button>' + planSaveButton());
    var code = $("planCode");
    code.disabled = !Array.isArray(detail.orderedPlanIds) || detail.orderedPlanIds.some(function (id) {
      return String(id) === String(plan.id);
    });
    if (code.disabled) code.closest("label").title = "此方案已有订单（含待付款），编码已锁定。";
    bindPlanForm(type, productId, "/admin/api/products/plans/" + planId, "PUT", planPriceBase(detail.plans, planId));
  }).catch(function (err) { toast(err.message); });
}

function catalogStatusButton(productId, planId, currentStatus) {
  var enabled = currentStatus === "ENABLED";
  return '<button class="secondary" type="button" onclick="toggleCatalogStatus(this,' + productId + ',' + planId +
    ',\'' + (enabled ? "DISABLED" : "ENABLED") + '\')">' + (enabled ? "禁用" : "启用") + '</button>';
}

function toggleCatalogStatus(button, productId, planId, status) {
  var path = planId == null ? "/admin/api/products/" + productId : "/admin/api/products/plans/" + planId;
  button.disabled = true;
  api(path + "/status?status=" + status, { method: "PATCH" }).then(function () {
    var editorOpen = button.isConnected;
    toast(status === "ENABLED" ? "已启用" : "已禁用");
    if (editorOpen && planId != null) closeSubModal();
    if (state.view === "commerce" && state.commerceTab === "products") renderProducts().catch(function (err) { toast(err.message); });
    if (editorOpen) return openProductDetail(productId);
  }).catch(function (err) { toast(err.message); }).finally(function () { button.disabled = false; });
}

function confirmCatalogDelete(productId, planId) {
  var label = planId == null ? "商品" : "方案";
  var message = planId == null ? "无方案且无订单的商品可删除。已有订单的商品可禁用。" : "删除后，此方案将从商城移除，历史订单仍可查询。";
  openSubModal("删除" + label, '<div class="risk-box">' + message + '</div>',
    '<button class="secondary" type="button" onclick="closeSubModal()">取消</button>' +
    '<button class="danger" type="button" onclick="deleteCatalogItem(' + productId + ',' + planId + ',this)">确认删除</button>');
}

function deleteCatalogItem(productId, planId, button) {
  button.disabled = true;
  var path = "/admin/api/products/" + (planId == null ? productId : "plans/" + planId);
  api(path, { method: "DELETE" }).then(function () {
    closeSubModal();
    if (planId != null) {
      toast("方案已删除");
      if (state.view === "commerce" && state.commerceTab === "products") renderProducts().catch(function (err) { toast(err.message); });
      return openProductDetail(productId);
    }
    closeModal();
    toast("商品已删除");
    return renderProducts();
  }).catch(function (err) {
    if (button.isConnected) button.disabled = false;
    toast(err.message);
  });
}

function openRiskConfirm(title, message, actionLabel, onConfirm, options) {
  options = options || {};
  var reasonId = options.reasonId || "riskReason";
  var body = '<div class="risk-box">' + escapeHtml(message) + '</div>';
  if (options.reason !== false) {
    body += '<div class="form-grid">' + textarea(reasonId, "操作原因", "", { required: options.reasonRequired !== false, hint: "会写入后台操作日志，便于后续审计" }) + '</div>';
  }
  openModal(title, body,
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button class="danger" type="button" onclick="confirmRiskAction()">' + escapeHtml(actionLabel || "确认") + '</button>');
  state.pendingRiskAction = function () {
    var reason = $(reasonId) ? $(reasonId).value.trim() : "";
    if (options.reasonRequired !== false && options.reason !== false && !reason) {
      toast("请填写操作原因");
      return;
    }
    onConfirm(reason);
  };
}

function confirmRiskAction() {
  if (typeof state.pendingRiskAction === "function") state.pendingRiskAction();
}

function dashboardAnalytics(filters) {
  return api("/admin/api/reports/analytics" + queryString({
    appId: filters.appId,
    granularity: filters.granularity || "DAY",
    metric: filters.metric || "PAID_AMOUNT",
    periods: filters.periods || "30"
  }));
}

function renderDashboard() {
  var filters = queryFilters("dashboard");
  return Promise.all([
    api("/admin/api/reports/overview" + queryString({appId: state.appScope})),
    api("/admin/api/reports/trend" + queryString({days: 14, appId: state.appScope})),
    api("/admin/api/reports/payment-summary" + queryString({appId: state.appScope})),
    dashboardAnalytics(filters)
  ]).then(function (res) {
    var overview = res[0], trend = res[1], summary = res[2] || {}, analytics = res[3] || {};
    var analyticsBar = '<div class="toolbar analytics-toolbar">' +
      select("analyticsGranularityFilter", "粒度", analyticsGranularityOptions(), filters.granularity || "DAY") +
      select("analyticsMetricFilter", "指标", analyticsMetricOptions(), filters.metric || "PAID_AMOUNT") +
      input("analyticsPeriodsFilter", "周期数", filters.periods || "30", "number") +
      '<button id="analyticsGenerateBtn" class="secondary" type="button" onclick="applyAnalyticsFilter(this)">生成统计</button>' +
      "</div>";
    $("dashboard").innerHTML =
      '<section class="operations-banner"><div><span class="operations-label"><i></i> 服务状态</span>' +
      '<h2>业务运行稳定，关键链路可用</h2><p>身份、交易与平台服务正在本地节点协同运行。</p></div>' +
      '<div class="operations-meta"><div><span>服务入口</span><b>/api</b></div><div><span>运行节点</span><b>0.0.0.0:8888</b></div><div><span>数据源</span><b>MYSQL / ACTIVE</b></div></div></section>' +
      '<div class="grid metrics">' +
      metric("APP", overview.appCount) +
      metric("用户", overview.userCount) +
      metric("设备", overview.deviceCount) +
      metric("会员", overview.memberCount) +
      metric("订单", overview.orderCount) +
      metric("已支付", overview.paidOrderCount) +
      metric("收入(元)", formatMoney(overview.paidAmountCents)) +
      metric("启动", overview.launchCount) +
      "</div>" +
      panel("统计分析", analyticsBar + '<div id="dashboardAnalyticsChart">' + renderAnalyticsChart(analytics) + '</div>', "analytics-panel") +
      '<div class="dashboard-pair">' +
        panel("近 14 天趋势", table([
          { title: "日期", key: "date" },
          { title: "订单", key: "orderCount" },
          { title: "支付订单", key: "paidOrderCount" },
          { title: "支付金额(元)", render: function (r) { return formatMoney(r.paidAmountCents); } },
          { title: "登录", key: "loginCount" },
          { title: "启动", key: "launchCount" }
        ], trend)) +
        panel("APP 收入排行", table([
          { title: "APP", key: "dimension" },
          { title: "订单", key: "orderCount" },
          { title: "支付订单", key: "paidOrderCount" },
          { title: "支付金额(元)", render: function (r) { return formatMoney(r.paidAmountCents); } }
        ], summary.byApp || [])) +
      '</div>' +
      panel("支付渠道分布", table([
        { title: "渠道", key: "dimension" },
        { title: "订单", key: "orderCount" },
        { title: "支付订单", key: "paidOrderCount" },
        { title: "支付金额(元)", render: function (r) { return formatMoney(r.paidAmountCents); } }
      ], summary.byPayChannel || []));
  });
}

function metric(label, value) {
  var formatted = formatValue(value);
  return '<div class="metric"><div class="label">' + label + '</div><div class="value" title="' +
    formatted + '">' + formatted + '</div></div>';
}

function applyAnalyticsFilter(button) {
  setFilters("dashboard", {
    granularity: $("analyticsGranularityFilter").value,
    metric: $("analyticsMetricFilter").value,
    periods: $("analyticsPeriodsFilter").value
  });
  var filters = queryFilters("dashboard");
  var chart = $("dashboardAnalyticsChart");
  button.setAttribute("aria-busy", "true");
  button.disabled = true;
  return dashboardAnalytics(filters).then(function (analytics) {
    if (chart.isConnected && state.view === "dashboard" && state.appScope === filters.appId) {
      chart.innerHTML = renderAnalyticsChart(analytics || {});
    }
  }).catch(function (err) {
    if (chart.isConnected && state.view === "dashboard" && state.appScope === filters.appId) {
      toast(err.message);
    }
  }).then(function () {
    button.removeAttribute("aria-busy");
    button.disabled = $("refreshBtn").disabled;
  });
}

function renderAnalyticsChart(data) {
  var points = data.points || [];
  var metricName = data.metric || "ORDER_COUNT";
  var label = analyticsMetricLabels[metricName] || metricName;
  var isAmount = metricName === "PAID_AMOUNT" || metricName === "REFUND_AMOUNT";
  var max = 0;
  var i;
  for (i = 0; i < points.length; i++) {
    max = Math.max(max, Number(points[i].value || 0));
  }
  var total = isAmount ? formatMoney(data.totalAmountCents || 0) : formatValue(data.totalValue || 0);
  if (!points.length) {
    return '<div class="chart-empty">暂无统计数据</div>';
  }
  var width = 720;
  var height = 220;
  var padLeft = 42;
  var padRight = 18;
  var padTop = 18;
  var padBottom = 38;
  var chartW = width - padLeft - padRight;
  var chartH = height - padTop - padBottom;
  var safeMax = max <= 0 ? 1 : max;
  var path = "";
  var area = "";
  var bars = "";
  var ticks = "";
  var lastIndex = points.length - 1;
  for (i = 0; i < points.length; i++) {
    var x = padLeft + (lastIndex <= 0 ? chartW / 2 : chartW * i / lastIndex);
    var y = padTop + chartH - chartH * Number(points[i].value || 0) / safeMax;
    path += (i === 0 ? "M" : "L") + x.toFixed(2) + " " + y.toFixed(2) + " ";
    area += (i === 0 ? "M" + x.toFixed(2) + " " + (padTop + chartH).toFixed(2) + " L" : "L") +
      x.toFixed(2) + " " + y.toFixed(2) + " ";
    var barW = Math.max(5, Math.min(26, chartW / Math.max(points.length, 1) * 0.42));
    var barH = padTop + chartH - y;
    bars += '<rect class="chart-bar" x="' + (x - barW / 2).toFixed(2) + '" y="' + y.toFixed(2) +
      '" width="' + barW.toFixed(2) + '" height="' + Math.max(1, barH).toFixed(2) + '"><title>' +
      escapeHtml(points[i].period + " / " + analyticsDisplayValue(points[i].value, isAmount)) +
      '</title></rect>';
    if (i === 0 || i === lastIndex || (points.length > 8 && i % Math.ceil(points.length / 4) === 0)) {
      ticks += '<text class="chart-tick" x="' + x.toFixed(2) + '" y="' + (height - 12) + '">' +
        escapeHtml(points[i].period) + '</text>';
    }
  }
  area += "L" + (padLeft + chartW).toFixed(2) + " " + (padTop + chartH).toFixed(2) + " Z";
  return '<div class="analytics-summary"><div><span>' + escapeHtml(label) + '</span><strong>' +
    analyticsDisplayValue(total, isAmount) + '</strong></div><div><span>范围</span><strong>' +
    escapeHtml(data.appId || "全部 APP") + '</strong></div></div>' +
    '<div class="chart-wrap"><svg class="line-chart" viewBox="0 0 ' + width + ' ' + height +
    '" role="img" aria-label="' + escapeHtml(label) + '趋势图">' +
    '<line class="chart-axis" x1="' + padLeft + '" y1="' + (padTop + chartH) + '" x2="' + (padLeft + chartW) +
    '" y2="' + (padTop + chartH) + '"></line>' +
    '<text class="chart-y" x="8" y="' + (padTop + 8) + '">' + escapeHtml(analyticsDisplayValue(max, isAmount)) + '</text>' +
    '<path class="chart-area" d="' + area + '"></path>' +
    bars +
    '<path class="chart-line" d="' + path + '"></path>' +
    ticks +
    '</svg></div>';
}

function analyticsDisplayValue(value, isAmount) {
  if (isAmount) {
    if (typeof value === "string") return value;
    return formatMoney(value);
  }
  return formatValue(value);
}

function loadApps() {
  if (!canView("apps")) return Promise.resolve([]);
  return api("/admin/api/apps").then(function (rows) {
    var picker = $("appScopeSelect");
    picker.replaceChildren(new Option("全部 APP", ""));
    (rows || []).forEach(function (app) { picker.add(new Option(app.appName, app.appId)); });
    picker.value = state.appScope;
    picker.title = picker.selectedOptions[0]?.text || "全部 APP";
    picker.onchange = function () {
      state.appScope = picker.value;
      picker.title = picker.selectedOptions[0]?.text || "全部 APP";
      state.pageByView = {};
      closeAllModals();
      renderCurrent();
    };
    return rows || [];
  });
}

function renderApps() {
  return loadApps().then(function (rows) {
    if (state.appScope) rows = rows.filter(function (app) { return app.appId === state.appScope; });
    $("apps").innerHTML =
      panelTitleActions("APP 列表",
        '<button type="button" onclick="openAppCreate()">新建 APP</button>' +
        '<button class="secondary" type="button" onclick="exportCsv(\'/admin/api/exports/apps?limit=5000\', \'apps.csv\')">导出</button>') +
      table([
        { title: "ID", key: "id" },
        { title: "APP ID", key: "appId" },
        { title: "名称", key: "appName" },
        { title: "类型", key: "appType" },
        { title: "密钥版本", key: "appSecretVersion" },
        { title: "手机号登录", render: function (r) { return badge(r.needMobileLogin ? "ENABLED" : "DISABLED"); } },
        { title: "密码登录", render: function (r) { return badge(r.allowPasswordLogin ? "ENABLED" : "DISABLED"); } },
        { title: "设备会员", render: function (r) { return badge(r.needDeviceVip ? "ENABLED" : "DISABLED"); } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openAppDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="downloadIntegrationPackage(' + r.id + ')">接入包</button>' +
              '<button class="small" onclick="openAppEdit(' + r.id + ')">编辑</button>' +
              '<button class="small" onclick="toggleApp(' + r.id + ', \'' + r.status + '\')">启停</button>' +
              '<button class="small" onclick="resetSecret(' + r.id + ')">重置密钥</button>' +
              '<button class="small danger" onclick="deleteApp(' + r.id + ')">删除</button>' +
              '</div>';
          }
        }
      ], rows) +
      '</div>';
  });
}

function downloadIntegrationPackage(id) {
  exportCsv("/admin/api/apps/" + id + "/integration-package", "lianpayhub-integration-" + id + ".md");
}

function formSection(title, fields, gridClass = "") {
  return '<fieldset class="form-section"><legend>' + escapeHtml(title) + '</legend><div class="form-grid ' + gridClass + '">' +
    fields + '</div></fieldset>';
}

function openAppCreate() {
  var basic = formSection("基本信息",
    input("appName", "APP 名称") +
    input("appId", "APP ID") +
    select("appType", "类型", [optionOf("STANDARD"), optionOf("DEVICE_ONLY"), optionOf("ADAPTER")], "STANDARD"));
  var account = formSection("账号与登录",
    checkbox("needMobileLogin", "手机号登录", true) +
    checkbox("allowPasswordLogin", "密码登录", false) +
    checkbox("singleAppAccount", "APP 单独账号", false, "使用 APP 单独账号时，会员和点数仅在本 APP 使用。") +
    checkbox("allowAvatarUpload", "头像上传", true), "form-options");
  var session = formSection("会话有效期",
    input("accessTokenMinutes", "Access Token 时长（分钟）", "30", { required: false, type: "number" }) +
    input("refreshTokenMinutes", "Refresh Token 时长（分钟）", "43200", { required: false, type: "number" }));
  var device = formSection("设备权益", checkbox("needDeviceVip", "设备会员", false));
  openModal("新建 APP", '<form id="appCreateForm" class="form-stack">' +
    basic + account + appPurchaseFields({}) + session + device + '</form>',
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button id="saveAppCreate" type="submit" form="appCreateForm">创建</button>');
  $("appName").required = true;
  $("appId").required = true;
  bindAppPurchase($("singleAppAccount"), $("appType"));
  $("appCreateForm").onsubmit = function (event) {
    event.preventDefault();
    createApp();
  };
}

async function createApp() {
  var button = $("saveAppCreate");
  if (button.disabled) return;
  var body = {
    appId: $("appId").value,
    appName: $("appName").value,
    appType: $("appType").value,
    needMobileLogin: $("needMobileLogin").checked,
    allowPasswordLogin: $("allowPasswordLogin").checked,
    singleAppAccount: $("singleAppAccount").checked,
    allowAvatarUpload: $("allowAvatarUpload").checked,
    accessTokenMinutes: $("accessTokenMinutes").value ? Number($("accessTokenMinutes").value) : 30,
    refreshTokenMinutes: $("refreshTokenMinutes").value ? Number($("refreshTokenMinutes").value) : 43200,
    needDeviceVip: $("needDeviceVip").checked
  };
  button.disabled = true;
  try {
    var purchase = readAppPurchase({}, body.singleAppAccount);
    if (purchase) body.purchase = purchase;
    var data = await api("/admin/api/apps", { method: "POST", body: body });
    closeModal();
    openSecretModal("APP 已创建", data.appId, data.appSecret, data.id);
    renderApps();
  } catch (err) {
    toast(err.message);
  } finally {
    button.disabled = false;
  }
}

function openAppDetail(id) {
  api("/admin/api/apps/" + id + "/aggregate").then(function (data) {
    var item = data.app;
    var body = detailList({
      "ID": item.id,
      "APP ID": item.appId,
      "名称": item.appName,
      "类型": item.appType,
      "密钥版本": item.appSecretVersion,
      "手机号登录": item.needMobileLogin,
      "密码登录": item.allowPasswordLogin,
      "APP 单独账号": item.singleAppAccount,
      "头像上传": item.allowAvatarUpload,
      "Access Token 时长": (item.accessTokenMinutes || 30) + " 分钟",
      "Refresh Token 时长": (item.refreshTokenMinutes || 43200) + " 分钟",
      "设备会员": item.needDeviceVip,
      "状态": item.status
    }) + sectionBlock("关键指标", statsGrid(data.stats)) +
      sectionBlock("套餐", compactTable([
        { title: "ID", key: "id" }, { title: "名称", key: "packageName" }, { title: "价格(元)", render: function (r) { return formatMoney(r.priceCents); } }, { title: "状态", render: function (r) { return badge(r.status); } }
      ], data.packages)) +
      sectionBlock("最近订单", compactTable([
        { title: "ID", key: "id" }, { title: "订单号", key: "orderNo" }, { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } }, { title: "状态", render: function (r) { return badge(r.payStatus); } }
      ], data.recentOrders)) +
      sectionBlock("最近设备", compactTable([
        { title: "ID", key: "id" }, { title: "设备码", key: "deviceCode" }, { title: "用户", key: "userId" }, { title: "最近启动", key: "lastLaunchAt" }
      ], data.recentDevices));
    openModal("APP 详情", body,
      '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(item.appId || "") + '\')">复制 APP ID</button>' +
      '<button type="button" onclick="openAppEdit(' + item.id + ')">编辑</button>' +
      '<button class="secondary" type="button" onclick="toggleApp(' + item.id + ', \'' + item.status + '\')">启停</button>' +
      '<button class="secondary" type="button" onclick="resetSecret(' + item.id + ')">重置密钥</button>' +
      '<button class="danger" type="button" onclick="deleteApp(' + item.id + ')">删除</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function pointBenefitFields(prefix, benefits, includeWelcome) {
  benefits = benefits || {};
  var fields = [["daily", "每日领取"], ["weekly", "每周领取"], ["monthly", "每月领取"]];
  if (includeWelcome) fields.unshift(["welcome", "新用户赠点"]);
  return '<div class="point-benefit-fields">' + fields.map(function (field) {
    var key = field[0];
    var value = benefits[key];
    var term = benefits.terms?.[key] || {};
    var defaultUnit = key === "welcome" ? "默认 1 年" : "默认 1 月";
    var inherit = prefix === "sharedBenefit" ? defaultUnit : prefix === "appBenefit" ? "继承全局" : "继承 APP";
    return '<fieldset class="point-benefit-rule"><legend>' + field[1] + '</legend>' +
      input(prefix + key, "额度", value == null ? "" : String(value),
        { type: "number", step: "0.000001", required: false,
          tooltip: "留空继承上一级额度，填 0 关闭该权益。" }) +
      input(prefix + key + "Name", "显示名称", term.name || "",
        { required: false, tooltip: "留空继承上一级名称。发放时保存到点数明细。" }) +
      input(prefix + key + "Validity", "有效期", term.validityAmount || "",
        { type: "number", step: "1", required: false }) +
      select(prefix + key + "Unit", "单位", [
        { value: "", label: inherit }, { value: "DAY", label: "天" },
        { value: "MONTH", label: "月" }, { value: "YEAR", label: "年" }
      ], term.validityUnit || "", { required: false }) +
      '</fieldset>';
  }).join("") + '</div>';
}

function readPointBenefits(prefix, includeWelcome) {
  var benefits = { terms: {} };
  var fields = includeWelcome ? ["welcome", "daily", "weekly", "monthly"] : ["daily", "weekly", "monthly"];
  fields.forEach(function (field) {
    var control = $(prefix + field);
    if (control.validity.badInput || (control.value &&
        !/^(?:\d{1,12}(?:\.\d{1,6})?|\.\d{1,6})$/.test(control.value))) {
      throw new Error("点数必须为非负数，整数最多 12 位，小数最多 6 位");
    }
    benefits[field] = control.value || null;
    var name = $(prefix + field + "Name").value.trim();
    var validity = $(prefix + field + "Validity");
    var amount = validity.valueAsNumber;
    var unit = $(prefix + field + "Unit").value;
    if (name.length > 128) throw new Error("点数显示名称最多 128 个字符");
    if (validity.validity.badInput || (validity.value &&
        (!Number.isInteger(amount) || amount < 1 || amount > 3650 || !unit)) || (unit && !validity.value)) {
      throw new Error("请同时填写有效期数值（1–3650）和单位，留空继承");
    }
    if (name || unit) benefits.terms[field] = {
      name: name || null, validityAmount: unit ? amount : null, validityUnit: unit || null
    };
  });
  return benefits;
}

function productPointBenefits(benefits) {
  var custom = benefits && ["daily", "weekly", "monthly"].some(function (key) {
    return benefits[key] != null || benefits.terms?.[key] != null;
  });
  return '<details id="productPointBenefits" class="point-benefit-details"><summary>点数权益 <span class="muted">' +
    (custom ? "已自定义" : "继承 APP") + '</span></summary>' +
    pointBenefitFields("productBenefit", benefits, false) + '</details>';
}

function appPurchaseFields(item) {
  return '<div id="appPurchaseSettings" class="form-stack">' +
    formSection("会员",
      checkbox("purchaseVip", "开放会员购买", item.vipPurchaseEnabled, "控制商城是否出售会员和永久授权。") +
      select("purchaseMembershipScope", "会员使用范围", [
        { value: "shared", label: "账号共享会员" }, { value: "app", label: "APP 专属会员" }
      ], item.sharedMembership ? "shared" : "app", {
        required: false, tooltip: "决定本 APP 是否认可账号共享会员。关闭商城购买后仍可设置。"
      })) +
    formSection("AI 点数", checkbox("purchasePoints", "开放点数购买", item.pointsPurchaseEnabled, "控制商城是否出售 AI 点数。") +
      select("purchasePointScope", "点数使用范围", [
        { value: "shared", label: "账号共享点数" }, { value: "app", label: "APP 专属点数" }
      ], item.independentPointWallet ? "app" : "shared", {
        required: false, tooltip: "决定点数能否在其他 APP 使用。"
      }) +
      input("purchaseValidityDays", "购买点数有效期（天）", item.pointValidityDays || 365, "number") +
      '<div id="appPointBenefitSettings" class="point-benefit-details"><h3>点数权益</h3>' +
      pointBenefitFields("appBenefit", item.pointBenefits, true) + '</div>' +
      '<div id="appSharedPointBenefitLink" class="point-benefit-details"><button class="secondary" type="button" ' +
      'onclick="openPointBenefitDefaults(true)">配置全局点数权益</button></div>') +
    formSection("人工付款", textarea("purchaseManualInstructions", "付款指引", item.manualPaymentInstructions || "", {
      required: false, hint: "填写收款方式、联系入口和确认时效。留空关闭人工下单。"
      }) + input("purchaseSupportUrl", "商城客服链接", item.purchaseSupportUrl || "", {
      required: false, type: "url", hint: "用于处理付款和到账问题，填写 HTTPS 链接"
      })) + '</div>';
}

function bindAppPurchase(singleAccount, appType) {
  var settings = $("appPurchaseSettings");
  var membershipScope = $("purchaseMembershipScope");
  var pointScope = $("purchasePointScope");
  var controls = settings.querySelectorAll("input, select, textarea");
  Object.assign($("purchaseValidityDays"), { min: "1", max: "3650", required: true });
  $("purchaseManualInstructions").maxLength = 1000;
  $("purchaseSupportUrl").maxLength = 512;

  function update() {
    var deviceOnly = appType?.value === "DEVICE_ONLY";
    var single = singleAccount.checked;
    settings.classList.toggle("hidden", deviceOnly);
    controls.forEach(function (control) { control.disabled = deviceOnly; });
    membershipScope.closest("label").classList.toggle("hidden", single);
    pointScope.closest("label").classList.toggle("hidden", single);
  }

  singleAccount.onchange = update;
  pointScope.onchange = update;
  if (appType) appType.onchange = update;
  update();
}

function readAppPurchase(current, singleAccount) {
  var settings = $("appPurchaseSettings");
  if (!settings || settings.classList.contains("hidden")) return null;
  var purchase = {
    vip: $("purchaseVip").checked,
    points: $("purchasePoints").checked,
    sharedMembership: singleAccount ? !!current.sharedMembership : $("purchaseMembershipScope").value === "shared",
    independentPointWallet: singleAccount ? !!current.independentPointWallet : $("purchasePointScope").value === "app",
    pointValidityDays: $("purchaseValidityDays").valueAsNumber,
    manualPaymentInstructions: $("purchaseManualInstructions").value,
    supportUrl: $("purchaseSupportUrl").value.trim()
  };
  purchase.pointBenefits = readPointBenefits("appBenefit", true);
  return purchase;
}

function openAppEdit(id) {
  api("/admin/api/apps").then(function (rows) {
    var item = findById(rows, id);
    if (!item) throw new Error("APP 不存在");
    var basic = formSection("基本信息", input("editAppName", "APP 名称", item.appName));
    var account = formSection("账号与登录",
      checkbox("editNeedMobileLogin", "手机号登录", !!item.needMobileLogin) +
      checkbox("editAllowPasswordLogin", "密码登录", !!item.allowPasswordLogin) +
      checkbox("editSingleAppAccount", "APP 单独账号", !!item.singleAppAccount, "使用 APP 单独账号时，会员和点数仅在本 APP 使用。") +
      checkbox("editAllowAvatarUpload", "头像上传", item.allowAvatarUpload !== false), "form-options");
    var session = formSection("会话有效期",
      input("editAccessTokenMinutes", "Access Token 时长(分钟)", item.accessTokenMinutes || 30, { required: false, type: "number" }) +
      input("editRefreshTokenMinutes", "Refresh Token 时长(分钟)", item.refreshTokenMinutes || 43200, { required: false, type: "number" }));
    var device = formSection("设备权益", checkbox("editNeedDeviceVip", "设备会员", !!item.needDeviceVip));
    var purchase = item.appType === "DEVICE_ONLY" ? "" : appPurchaseFields(item);
    openModal("编辑 APP", '<form id="appEditForm" class="form-stack">' +
      basic + account + purchase + device + session + '</form>',
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button id="saveAppEdit" type="submit" form="appEditForm">保存</button>');
    $("editAppName").required = true;
    if (purchase) bindAppPurchase($("editSingleAppAccount"));
    $("appEditForm").onsubmit = function (event) {
      event.preventDefault();
      saveAppEdit(item);
    };
  }).catch(function (err) { toast(err.message); });
}

async function saveAppEdit(current) {
  var button = $("saveAppEdit");
  if (button.disabled) return;
  var id = current.id;
  var body = {
      appName: $("editAppName").value,
      needMobileLogin: $("editNeedMobileLogin").checked,
      allowPasswordLogin: $("editAllowPasswordLogin").checked,
      singleAppAccount: $("editSingleAppAccount").checked,
      allowAvatarUpload: $("editAllowAvatarUpload").checked,
      accessTokenMinutes: $("editAccessTokenMinutes").value ? Number($("editAccessTokenMinutes").value) : 30,
      refreshTokenMinutes: $("editRefreshTokenMinutes").value ? Number($("editRefreshTokenMinutes").value) : 43200,
      needDeviceVip: $("editNeedDeviceVip").checked,
      enableUserAiKey: !!(current && current.enableUserAiKey),
      defaultAiQuotaUnits: current ? current.defaultAiQuotaUnits : 0,
      defaultAiProviderCode: current ? current.defaultAiProviderCode : null
  };
  try {
    var purchase = readAppPurchase(current, body.singleAppAccount);
    if (purchase) body.purchase = purchase;
  } catch (err) {
    toast(err.message);
    return;
  }
  var save = async function () {
    button.disabled = true;
    var confirm = $("confirmAppAccountMerge");
    if (confirm) confirm.disabled = true;
    try {
      await api("/admin/api/apps/" + id, { method: "PUT", body: body });
      closeAllModals();
      toast("APP 已更新");
      renderApps();
    } catch (err) {
      toast(err.message);
    } finally {
      button.disabled = false;
      if (confirm) confirm.disabled = false;
    }
  };
  if (!current.singleAppAccount || body.singleAppAccount) return save();
  button.disabled = true;
  try {
    var preview = await api("/admin/api/apps/" + id + "/account-scope/preview");
    if (!button.isConnected) return;
    showAccountScopeMergeDialog(preview, function (choices) {
      body.accountMergeChoices = choices;
      return save();
    });
  } catch (err) {
    toast(err.message);
  } finally {
    button.disabled = false;
  }
}

function showAccountScopeMergeDialog(preview, onConfirm) {
  var conflicts = preview.conflicts || [];
  var usernameConflicts = preview.usernameConflicts || [];
  if (!conflicts.length && !usernameConflicts.length) {
    if (window.confirm("没有手机号冲突。APP 单独账号将转为全局账号，继续？")) onConfirm([]);
    return;
  }
  var rows = conflicts.map(function (item, index) {
    return '<tr><td>' + escapeHtml(item.mobile) + '</td><td>' + escapeHtml(String(item.sourceUserId)) +
      ' / ' + escapeHtml(item.sourceUsername || "未设置用户名") + '</td><td>' +
      escapeHtml(String(item.globalUserId)) + ' / ' + escapeHtml(item.globalUsername || "未设置用户名") +
      '</td><td><select id="accountMergePolicy' + index + '"><option value="GLOBAL_WINS">保留全局账号数据</option>' +
      '<option value="APP_WINS">保留此 APP 账号数据</option></select></td></tr>';
  }).join("") + usernameConflicts.map(function (item, index) {
    return '<tr><td>' + escapeHtml(item.mobile) + '</td><td>' + escapeHtml(String(item.sourceUserId)) +
      ' / ' + escapeHtml(item.sourceUsername) + '</td><td>' + escapeHtml(String(item.globalUserId)) +
      ' / ' + escapeHtml(item.globalUsername) + '</td><td><input id="accountReplacementUsername' + index +
      '" value="' + escapeHtml(item.sourceUsername + "_app") + '" placeholder="输入新的全局用户名" /></td></tr>';
  }).join("");
  openSubModal("合并 APP 单独账号", '<p>同手机号账号将合并到全局账号。用户名冲突的 APP 账号需要指定新的全局用户名。</p>' +
    '<p>账号密码以全局账号为准；数据优先级用于配置和文件冲突。</p>' +
    '<div class="table-wrap"><table><thead><tr><th>手机号</th><th>APP 账号</th><th>全局账号</th><th>数据优先级</th></tr></thead><tbody>' +
    rows + '</tbody></table></div>',
    '<button class="secondary" type="button" onclick="closeSubModal()">返回编辑</button>' +
    '<button id="confirmAppAccountMerge" type="button">确认合并并保存</button>');
  $("confirmAppAccountMerge").onclick = function () {
    var choices = conflicts.map(function (item, index) { return {
      sourceUserId: item.sourceUserId, targetUserId: item.globalUserId,
      dataPolicy: $("accountMergePolicy" + index).value
    }; });
    usernameConflicts.forEach(function (item, index) { choices.push({
      sourceUserId: item.sourceUserId,
      replacementUsername: $("accountReplacementUsername" + index).value
    }); });
    if (window.confirm("将处理 " + choices.length + " 个账号冲突。合并不可自动撤销，继续？")) onConfirm(choices);
  };
}

function toggleApp(id, status) {
  var next = status === "ENABLED" ? "DISABLED" : "ENABLED";
  openRiskConfirm("确认变更 APP 状态", "即将把 APP 状态改为「" + labelOf(next) + "」，可能影响外部项目接入。", "确认变更", function (reason) {
    api("/admin/api/apps/" + id + "/status", {
      method: "PATCH",
      body: { status: next, confirmReason: reason }
    }).then(function () {
      toast("状态已更新");
      closeModal();
      renderApps();
    }).catch(function (err) { toast(err.message); });
  });
}

function openSecretModal(title, appId, secret, id) {
  openModal(title, detailList({
    "APP": appId,
    "Secret": secret,
    "提示": "该 Secret 只建议在此时复制保存，后续可再次重置生成新值"
  }), '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(secret || '') + '\')">一键复制 Secret</button>' +
    '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
}

function resetSecret(id) {
  openRiskConfirm("确认重置 APP 密钥", "重置后旧密钥会失效，已接入项目需要同步更新配置。", "确认重置", function (reason) {
    api("/admin/api/apps/" + id + "/reset-secret", { method: "POST", body: { confirmReason: reason } }).then(function (data) {
      closeModal();
      openSecretModal("新 Secret 已生成", data.appId, data.appSecret, id);
      renderApps();
    }).catch(function (err) { toast(err.message); });
  });
}

function deleteApp(id) {
  openRiskConfirm("确认删除 APP", "删除仅允许在 APP 下没有套餐、订单、绑定和设备数据时执行。", "确认删除", function (reason) {
    api("/admin/api/apps/" + id, { method: "DELETE", body: { confirmReason: reason } }).then(function () {
      toast("APP 已删除");
      closeModal();
      renderApps();
    }).catch(function (err) { toast(err.message); });
  });
}

function paymentChannelOptions(includeAll) {
  var values = includeAll ? [{ value: "", label: "全部渠道" }] : [];
  return values.concat([
    optionOf("ALIPAY"),
    optionOf("WECHAT"),
    optionOf("AGGREGATE")
  ]);
}

function analyticsMetricOptions() {
  var values = [];
  var key;
  for (key in analyticsMetricLabels) {
    values.push({ value: key, label: analyticsMetricLabels[key] });
  }
  return values;
}

function analyticsGranularityOptions() {
  return [
    { value: "DAY", label: analyticsGranularityLabels.DAY },
    { value: "MONTH", label: analyticsGranularityLabels.MONTH },
    { value: "YEAR", label: analyticsGranularityLabels.YEAR }
  ];
}

function paymentConfigStatusOptions(includeAll) {
  var values = includeAll ? [{ value: "", label: "全部状态" }] : [];
  return values.concat([
    optionOf("ENABLED"),
    optionOf("DISABLED")
  ]);
}

function notificationStatusOptions(includeAll) {
  var values = includeAll ? [{ value: "", label: "全部状态" }] : [];
  return values.concat([
    optionOf("ENABLED"),
    optionOf("DISABLED")
  ]);
}

function notificationProviderOptions(type, includeAll) {
  var values = includeAll ? [{ value: "", label: "全部平台" }] : [];
  var providers = type === "SMS" ? [
    { value: "aliyun", label: "阿里云" },
    { value: "tencent", label: "腾讯云" },
    { value: "aggregate", label: "聚合短信" },
    { value: "local", label: "本地日志" }
  ] : [
    { value: "smtp", label: "SMTP 邮箱" },
    { value: "aliyun-dm", label: "阿里云邮件推送" },
    { value: "tencent-ses", label: "腾讯云 SES" },
    { value: "sendcloud", label: "SendCloud" },
    { value: "mailgun", label: "Mailgun" },
    { value: "local", label: "本地日志" }
  ];
  return values.concat(providers);
}

function notificationPrefix(type) {
  return type === "SMS" ? "smsCfg" : "emailCfg";
}

function notificationViewKey(type) {
  return type === "SMS" ? "smsConfigs" : "emailConfigs";
}

function notificationDefault(type, provider) {
  var map = notificationDefaults[type] || {};
  return map[provider] || map.local || {
    displayName: labelOf(provider),
    senderName: "懒一夕",
    senderAddress: "",
    endpoint: "",
    templateCode: "",
    accessKeyId: "",
    accessKeySecret: "",
    secretId: "",
    secretKey: "",
    sdkAppId: "",
    region: "",
    configJson: "{}",
    credentialJson: ""
  };
}

function bindNotificationProviderDefault(type) {
  var prefix = notificationPrefix(type);
  var provider = $(prefix + "CreateProvider");
  if (!provider) return;
  if (type === "SMS") syncSmsProviderFields(prefix + "Create", provider.value);
  syncNotificationExtraFields(type, prefix + "Create", provider.value);
  provider.addEventListener("change", function () {
    var d = notificationDefault(type, provider.value);
    var config = parseJsonObject(d.configJson || "{}");
    var credential = parseJsonObject(d.credentialJson || "{}");
    $(prefix + "CreateName").value = d.displayName || "";
    $(prefix + "CreateSenderName").value = d.senderName || "";
    $(prefix + "CreateSenderAddress").value = d.senderAddress || "";
    $(prefix + "CreateEndpoint").value = d.endpoint || "";
    var template = $(prefix + "CreateTemplateCode");
    if (template) template.value = d.templateCode || "";
    var accessKeyId = $(prefix + "CreateAccessKeyId");
    if (accessKeyId) accessKeyId.value = d.accessKeyId || "";
    var accessKeySecret = $(prefix + "CreateAccessKeySecret");
    if (accessKeySecret) accessKeySecret.value = d.accessKeySecret || "";
    var secretId = $(prefix + "CreateSecretId");
    if (secretId) secretId.value = d.secretId || "";
    var secretKey = $(prefix + "CreateSecretKey");
    if (secretKey) secretKey.value = d.secretKey || "";
    var sdkAppId = $(prefix + "CreateSdkAppId");
    if (sdkAppId) sdkAppId.value = d.sdkAppId || "";
    var region = $(prefix + "CreateRegion");
    if (region) region.value = d.region || "";
    setNotificationExtraDefaults(type, prefix + "Create", provider.value, config, credential);
    if (type === "SMS") syncSmsProviderFields(prefix + "Create", provider.value);
    syncNotificationExtraFields(type, prefix + "Create", provider.value);
  });
}

function renderPaymentConfigs(page) {
  if (typeof page === "number") setPage("paymentConfigs", page);
  page = currentPage("paymentConfigs");
  return api("/admin/api/payment-configs?page=" + page + "&size=20").then(function (data) {
    var rows = pageContent(data);
    $("paymentConfigs").innerHTML =
      panelTitleActions("支付配置列表",
        '<button type="button" onclick="openPaymentConfigCreate()">新建配置</button>' +
        '<button class="secondary" type="button" onclick="exportPaymentConfigs()">导出</button>') +
      table([
        { title: "ID", key: "id" },
        { title: "渠道", render: function (r) { return formatValue(r.payChannel); } },
        { title: "提供方", key: "providerCode" },
        { title: "商户号", key: "merchantId" },
        { title: "凭据", render: function (r) { return r.credentialConfigured ? "已配置" : "未配置"; } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openPaymentConfigEdit(' + r.id + ')">编辑</button>' +
              '<button class="small" onclick="openPaymentConfigDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="checkPaymentConfig(' + r.id + ')">检查</button>' +
              '<button class="small" onclick="togglePaymentConfig(' + r.id + ', \'' + r.status + '\')">启停</button>' +
              '<button class="small danger" onclick="deletePaymentConfig(' + r.id + ')">删除</button>' +
              '</div>';
          }
        }
      ], rows) +
      renderPager("paymentConfigs", pageMeta(data), "renderPaymentConfigs") +
      '</div>';
  });
}

function applyPaymentConfigFilter() {
  renderPaymentConfigs(0);
}

function renderPaymentConfigForm(prefix, item, mode) {
  var normal = Object.assign({ channelAppId: item.channelAppId, notifyUrl: item.notifyUrl }, parseJsonObject(item.configJson));
  var credential = parseJsonObject(item.credentialJson);
  var channel = item.payChannel || "ALIPAY";
  var channels = paymentChannelOptions(false);
  if (!channels.some(function (option) { return option.value === channel; })) channels.push(optionOf(channel));
  return '<div class="form-grid payment-config-form">' +
    select(prefix + "Channel", "支付渠道", channels, channel) +
    input(prefix + "Provider", "提供方编码", item.providerCode || providerDefaultFor(channel)) +
    paymentChannelFields(prefix, channel, item, normal, credential, mode) +
    '</div>';
}

function paymentChannelFields(prefix, channel, item, normal, credential, mode) {
  if (channel === "ALIPAY") return alipayPaymentFields(prefix, item, normal, credential, mode);
  if (channel === "WECHAT") return wechatPaymentFields(prefix, item, normal, credential, mode);
  return aggregatePaymentFields(prefix, item, normal, credential, mode);
}

function alipayPaymentFields(prefix, item, normal, credential, mode) {
  var links = alipayOpenLinks();
  var sandbox = normal.sandbox === true;
  return noteBlock(alipayConfigHint()) +
    inputWithLink(prefix + "Merchant", "支付宝商户 PID", item.merchantId || "", links.pid, "", { required: false, hint: "直连应用通常可不填；仅部分场景需要" }) +
    checkbox(prefix + "Sandbox", "启用沙箱模式", sandbox) +
    checkbox(prefix + "ShopMobileWeb", "商城启用手机网站支付", normal.shopMobileWebEnabled === true) +
    select(prefix + "DefaultPayMode", "默认拉起方式", [
      { value: "QR", label: "扫码支付/二维码" },
      { value: "PAGE", label: "浏览器网页支付" },
      { value: "APP", label: "App SDK 支付" }
    ], envValue(normal, "sandboxDefaultPayMode", "prodDefaultPayMode", "defaultPayMode", sandbox) || "PAGE") +
    sectionTitle(envTitle(sandbox)) +
    inputWithLink(prefix + "EnvAppId", sandbox ? "沙箱 AppId" : "正式 AppId", envValue(normal, "sandboxAppId", "prodAppId", "channelAppId", sandbox), currentAlipayLink(links, sandbox, 'app'), "", { hint: sandbox ? "沙箱应用 AppId" : "正式环境应用 AppId" }) +
    input(prefix + "EnvGatewayUrl", sandbox ? "沙箱网关" : "正式网关", envValue(normal, "sandboxGatewayUrl", "prodGatewayUrl", "gatewayUrl", sandbox) || alipayGatewayDefault(sandbox), { required: false }) +
    input(prefix + "EnvNotifyUrl", sandbox ? "沙箱异步回调" : "正式异步回调", envValue(normal, "sandboxNotifyUrl", "prodNotifyUrl", "notifyUrl", sandbox) || paymentNotifyTemplate("ALIPAY"), { required: false }) +
    input(prefix + "EnvReturnUrl", sandbox ? "沙箱同步跳转" : "正式同步跳转", envValue(normal, "sandboxReturnUrl", "prodReturnUrl", "returnUrl", sandbox) || paymentReturnTemplate(), { required: false }) +
    input(prefix + "EnvSignType", sandbox ? "沙箱签名方式" : "正式签名方式", envValue(normal, "sandboxSignType", "prodSignType", "signType", sandbox) || "RSA2", { required: false }) +
    textareaWithLink(prefix + "EnvPrivateKey", sandbox ? (mode === "edit" ? "沙箱应用私钥（留空不修改）" : "沙箱应用私钥") : (mode === "edit" ? "正式应用私钥（留空不修改）" : "正式应用私钥"), envCredentialValue(credential, "sandboxMerchantPrivateKey", "prodMerchantPrivateKey", "merchantPrivateKey", sandbox), links.key, "", { required: mode !== "edit" }) +
    textareaWithLink(prefix + "EnvAlipayPublicKey", sandbox ? (mode === "edit" ? "沙箱支付宝公钥（留空不修改）" : "沙箱支付宝公钥") : (mode === "edit" ? "正式支付宝公钥（留空不修改）" : "正式支付宝公钥"), envCredentialValue(credential, "sandboxAlipayPublicKey", "prodAlipayPublicKey", "alipayPublicKey", sandbox), links.key, "", { required: mode !== "edit" });
}

function wechatPaymentFields(prefix, item, normal, credential, mode) {
  return sectionTitle("商户与支付方式") +
    input(prefix + "Merchant", "微信商户号 mchId", item.merchantId || "") +
    input(prefix + "ChannelApp", "微信 AppId", item.channelAppId || "") +
    input(prefix + "Notify", "支付通知地址", item.notifyUrl || paymentNotifyTemplate("WECHAT"), { required: false }) +
    select(prefix + "DefaultPayMode", "默认拉起方式", [
      { value: "QR", label: "Native 扫码支付" },
      { value: "PAGE", label: "H5/浏览器支付" },
      { value: "APP", label: "App 支付" }
    ], normal.defaultPayMode || "QR") +
    sectionTitle("签名凭据") +
    input(prefix + "SerialNo", "商户证书序列号", normal.merchantSerialNo || "", { required: false }) +
    input(prefix + "ApiV3Key", mode === "edit" ? "APIv3 密钥（留空不修改）" : "APIv3 密钥", credential.apiV3Key || "", { type: "password", required: mode !== "edit" }) +
    textarea(prefix + "PrivateKey", mode === "edit" ? "商户私钥（留空不修改）" : "商户私钥", credential.merchantPrivateKey || "", { required: mode !== "edit" });
}

function aggregatePaymentFields(prefix, item, normal, credential, mode) {
  return sectionTitle("商户与支付方式") +
    input(prefix + "Merchant", "聚合商户号", item.merchantId || "") +
    input(prefix + "ChannelApp", "渠道应用 ID", item.channelAppId || "", { required: false }) +
    input(prefix + "Notify", "回调地址", item.notifyUrl || paymentNotifyTemplate("AGGREGATE"), { required: false }) +
    input(prefix + "GatewayUrl", "聚合支付网关", normal.gatewayUrl || "") +
    select(prefix + "DefaultPayMode", "默认拉起方式", [
      { value: "QR", label: "二维码/收银台链接" },
      { value: "PAGE", label: "浏览器收银台" },
      { value: "APP", label: "客户端参数" }
    ], normal.defaultPayMode || "PAGE") +
    sectionTitle("签名凭据") +
    input(prefix + "ApiKey", mode === "edit" ? "API Key（留空不修改）" : "API Key", credential.apiKey || "", { type: "password", required: mode !== "edit" }) +
    input(prefix + "SignSecret", mode === "edit" ? "签名密钥（留空不修改）" : "签名密钥", credential.signSecret || "", { type: "password", required: mode !== "edit" });
}

function bindPaymentChannelForm(prefix, item, mode) {
  var channel = $(prefix + "Channel");
  channel.paymentConfigDraft = item;
  channel.disabled = mode === "edit";
  if (mode === "create") {
    channel.addEventListener("change", function () {
      openPaymentConfigForm({ payChannel: channel.value, providerCode: providerDefaultFor(channel.value) }, mode);
    });
  }
  var sandbox = $(prefix + "Sandbox");
  if (!sandbox) return;
  var editedSandbox = sandbox.checked;
  sandbox.addEventListener("change", function () {
    openPaymentConfigForm(Object.assign({}, item, paymentConfigBody(prefix, false, editedSandbox)), mode);
  });
}

function openPaymentConfigForm(item, mode) {
  var editing = mode === "edit";
  var prefix = editing ? "payCfgEdit" : "payCfgCreate";
  var footer = editing ? '<button class="danger" type="button" onclick="deletePaymentConfig(' + item.id + ')">删除</button>' : '';
  footer += '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    (editing ? '<button type="button" onclick="savePaymentConfigEdit(' + item.id + ')">保存</button>' :
      '<button type="button" onclick="createPaymentConfig()">创建</button>');
  openModal(editing ? "编辑支付配置" : "新建支付配置", renderPaymentConfigForm(prefix, item, mode), footer);
  bindPaymentChannelForm(prefix, item, mode);
}

function openPaymentConfigCreate() {
  openPaymentConfigForm({ payChannel: "ALIPAY", providerCode: providerDefaultFor("ALIPAY") }, "create");
}

function createPaymentConfig() {
  api("/admin/api/payment-configs", {
    method: "POST",
    requirePaymentSaveResponse: true,
    body: Object.assign({
      appId: "__PLATFORM__",
      payChannel: $("payCfgCreateChannel").value
    }, paymentConfigBody("payCfgCreate", true))
  }).then(function () {
    toast("支付配置已创建");
    closeModal();
    renderPaymentConfigs(0);
  }).catch(function (err) { toast(err.message); });
}

function openPaymentConfigDetail(id) {
  api("/admin/api/payment-configs/" + id).then(function (item) {
    openModal("支付配置详情", detailList({
      "ID": item.id,
      "渠道": item.payChannel,
      "提供方": item.providerCode,
      "商户号": item.merchantId,
      "渠道 APP ID": item.channelAppId,
      "回调地址": item.notifyUrl,
      "建议回调路径": paymentNotifyTemplate(item.payChannel),
      "敏感凭据": item.credentialConfigured ? "已配置" : "未配置",
      "状态": item.status,
      "创建时间": item.createdAt,
      "更新时间": item.updatedAt
    }), '<button type="button" onclick="openPaymentConfigEdit(' + id + ')">编辑</button>' +
      '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(paymentNotifyTemplate(item.payChannel)) + '\')">复制回调路径</button>' +
      '<button class="danger" type="button" onclick="deletePaymentConfig(' + id + ')">删除</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function checkPaymentConfig(id) {
  api("/admin/api/payment-configs/" + id + "/check").then(function (data) {
    var warnings = data.warnings && data.warnings.length ? data.warnings.join("\n") : "配置检查通过";
    openModal("支付配置检查", detailList({
      "是否就绪": data.ready ? "是" : "否",
      "建议回调路径": data.suggestedNotifyPath,
      "检查结果": warnings
    }), '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(data.suggestedNotifyPath || "") + '\')">复制回调路径</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function openPaymentConfigEdit(id) {
  api("/admin/api/payment-configs/" + id).then(function (item) {
    openPaymentConfigForm(Object.assign({}, item, { credentialJson: "" }), "edit");
  }).catch(function (err) { toast(err.message); });
}

function savePaymentConfigEdit(id) {
  api("/admin/api/payment-configs/" + id, {
    method: "PUT",
    requirePaymentSaveResponse: true,
    body: Object.assign({ mergeCredentials: true }, paymentConfigBody("payCfgEdit", false))
  }).then(function () {
    toast("支付配置已更新");
    closeModal();
    renderPaymentConfigs(currentPage("paymentConfigs"));
  }).catch(function (err) { toast(err.message); });
}

function togglePaymentConfig(id, status) {
  api("/admin/api/payment-configs/" + id + "/status", {
    method: "PATCH",
    body: { status: status === "ENABLED" ? "DISABLED" : "ENABLED" }
  }).then(function () {
    toast("支付配置状态已更新");
    renderPaymentConfigs(currentPage("paymentConfigs"));
  }).catch(function (err) { toast(err.message); });
}

function deletePaymentConfig(id) {
  if (!confirm("确定删除这个支付配置？")) return;
  api("/admin/api/payment-configs/" + id, { method: "DELETE" }).then(function () {
    toast("支付配置已删除");
    closeModal();
    renderPaymentConfigs(currentPage("paymentConfigs"));
  }).catch(function (err) { toast(err.message); });
}

function renderSmsConfigs(page) {
  return renderNotificationConfigs("SMS", page);
}

function renderEmailConfigs(page) {
  return renderNotificationConfigs("EMAIL", page);
}

function renderNotificationConfigs(type, page) {
  var viewKey = notificationViewKey(type);
  if (typeof page === "number") setPage(viewKey, page);
  page = currentPage(viewKey);
  return api("/admin/api/notification-configs?channelType=" + type + "&page=" + page + "&size=20").then(function (data) {
    var rows = pageContent(data);
    if (type === "SMS") {
      setFilters("smsSendLogs", queryFilters("smsSendLogs"));
      return api("/admin/api/notification-configs/sms/logs?page=" + currentPage("smsSendLogs") + "&size=10").then(function (logData) {
        $(viewKey).innerHTML =
          panelTitleActions("短信配置列表",
            '<button type="button" onclick="openNotificationConfigCreate(\'SMS\')">新建配置</button>' +
            '<button class="secondary" type="button" onclick="exportNotificationConfigs(\'SMS\')">导出</button>') +
          table([
            { title: "ID", key: "id" },
            { title: "平台", render: function (r) { return formatValue(r.providerCode); } },
            { title: "名称", key: "displayName" },
            { title: "签名", key: "senderName" },
            { title: "地址", key: "senderAddress" },
            { title: "服务地址", key: "endpoint" },
            { title: "凭据", render: function (r) { return r.credentialConfigured ? "已配置" : "未配置"; } },
            { title: "状态", render: function (r) { return badge(r.status); } },
            {
              title: "操作",
              render: function (r) {
                return '<div class="actions">' +
                  '<button class="small" onclick="openNotificationConfigEdit(' + r.id + ')">编辑</button>' +
                  '<button class="small" onclick="openNotificationConfigDetail(' + r.id + ')">详情</button>' +
                  '<button class="small" onclick="toggleNotificationConfig(' + r.id + ', \'' + r.status + '\')">启停</button>' +
                  '<button class="small danger" onclick="deleteNotificationConfig(' + r.id + ', \'' + type + '\')">删除</button>' +
                  '</div>';
              }
            }
          ], rows) +
          renderPager(viewKey, pageMeta(data), "renderSmsConfigs") +
          '<div style="height:12px"></div>' +
          panel("最近短信发送记录", table([
            { title: "ID", key: "id" },
            { title: "平台", render: function (r) { return formatValue(r.providerCode); } },
            { title: "通道ID", key: "configId" },
            { title: "APP ID", key: "appId" },
            { title: "手机号", key: "mobile" },
            { title: "模板编码", key: "templateCode" },
            { title: "消息ID", key: "messageId" },
            { title: "结果", render: function (r) { return r.success ? badge("SUCCESS") : badge("FAILED"); } },
            { title: "说明", key: "resultMessage" },
            { title: "时间", key: "createdAt" }
          ], pageContent(logData)) + renderPager("smsSendLogs", pageMeta(logData), "renderSmsSendLogs"));
      });
    }
    $(viewKey).innerHTML =
      panelTitleActions("邮件配置列表",
        '<button type="button" onclick="openNotificationConfigCreate(\'EMAIL\')">新建配置</button>' +
        '<button class="secondary" type="button" onclick="openEmailSendModal()">发送测试邮件</button>' +
        '<button class="secondary" type="button" onclick="exportNotificationConfigs(\'EMAIL\')">导出</button>') +
      table([
        { title: "ID", key: "id" },
        { title: "平台", render: function (r) { return formatValue(r.providerCode); } },
        { title: "名称", key: "displayName" },
        { title: "发件人", key: "senderName" },
        { title: "地址", key: "senderAddress" },
        { title: "服务地址", key: "endpoint" },
        { title: "凭据", render: function (r) { return r.credentialConfigured ? "已配置" : "未配置"; } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openNotificationConfigEdit(' + r.id + ')">编辑</button>' +
              '<button class="small" onclick="openNotificationConfigDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="toggleNotificationConfig(' + r.id + ', \'' + r.status + '\')">启停</button>' +
              '<button class="small danger" onclick="deleteNotificationConfig(' + r.id + ', \'' + type + '\')">删除</button>' +
              '</div>';
          }
        }
      ], rows) +
      renderPager(viewKey, pageMeta(data), "renderEmailConfigs") +
      '</div>';
  });
}

function renderSmsSendLogs(page) {
  if (typeof page === "number") setPage("smsSendLogs", page);
  return renderSmsConfigs(currentPage("smsConfigs"));
}

function panelTitleActions(title, actions) {
  return '<div class="panel"><div class="panel-title panel-title-split"><div>' + title + '</div><div class="panel-title-actions">' + actions + '</div></div>';
}

function renderNotificationConfigForm(type, prefix, item, mode) {
  var config = parseJsonObject(item.configJson || "{}");
  var credential = parseJsonObject(mode === "edit" ? "{}" : (item.credentialJson || "{}"));
  return '<div class="form-grid notification-config-form">' +
    select(prefix + "Provider", "平台", notificationProviderOptions(type, false), item.providerCode) +
    input(prefix + "Name", "配置名称", item.displayName) +
    input(prefix + "SenderName", type === "SMS" ? "短信签名" : "发件名称", item.senderName) +
    input(prefix + "SenderAddress", type === "SMS" ? "发送签名/扩展码" : "发件邮箱", item.senderAddress, { required: false }) +
    input(prefix + "Endpoint", "服务地址", item.endpoint, { required: false }) +
    (type === "SMS" ? renderSmsConfigFields(prefix, item, item.providerCode, mode) + renderSmsExtraFields(prefix, item.providerCode, config, credential, mode) : renderEmailExtraFields(prefix, item.providerCode, config, credential, mode)) +
    '</div>';
}

function openNotificationConfigCreate(type) {
  var prefix = notificationPrefix(type) + "Create";
  var item = Object.assign({ providerCode: type === "SMS" ? "aliyun" : "smtp" }, notificationDefault(type, type === "SMS" ? "aliyun" : "smtp"));
  openModal(type === "SMS" ? "新建短信配置" : "新建邮件配置", renderNotificationConfigForm(type, prefix, item, "create"),
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button type="button" onclick="createNotificationConfig(\'' + type + '\')">创建</button>');
  bindNotificationProviderDefault(type);
}

function openSmsSendCodeModal(configId) {
  api("/admin/api/notification-configs?channelType=SMS&page=0&size=100").then(function (data) {
    var rows = pageContent(data);
    var current = null;
    if (configId) {
      current = rows.find(function (item) { return Number(item.id) === Number(configId); }) || null;
    }
    openModal("发送测试短信", '<div class="form-grid send-form">' +
      input("smsSendAppId", "APP ID", current && current.appId ? current.appId : "", { required: false }) +
      input("smsSendMobile", "手机号", "13800000000") +
      input("smsSendCode", "验证码", "123456") +
      checkbox("smsSendReal", "真实发送（默认关闭，关闭时走本地日志通道）", false) +
      '</div>',
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="sendSmsCodeMessage(' + (configId ? Number(configId) : 'null') + ')">发送</button>');
  }).catch(function (err) { toast(err.message); });
}

function sendSmsCodeMessage(configId) {
  api("/admin/api/notification-configs/sms/send-code", {
    method: "POST",
    body: {
      configId: configId ? Number(configId) : null,
      appId: $("smsSendAppId").value,
      mobile: $("smsSendMobile").value,
      code: $("smsSendCode").value,
      realSend: $("smsSendReal").checked
    }
  }).then(function (data) {
    toast(data.message || ($("smsSendReal").checked ? "短信已发送" : "测试短信已写入本地日志"));
    closeModal();
    renderSmsConfigs(currentPage("smsConfigs"));
  }).catch(function (err) { toast(err.message); });
}

function createNotificationConfig(type) {
  var prefix = notificationPrefix(type) + "Create";
  var body = notificationBody(type, prefix);
  body.channelType = type;
  api("/admin/api/notification-configs", {
    method: "POST",
    body: body
  }).then(function () {
    toast(type === "SMS" ? "短信配置已创建" : "邮件配置已创建");
    closeModal();
    if (type === "SMS") renderSmsConfigs(0); else renderEmailConfigs(0);
  }).catch(function (err) { toast(err.message); });
}

function renderEmailSendPanel(rows) {
  var options = [{ value: "", label: "自动选择启用通道" }].concat(rows.map(function (item) {
    return { value: String(item.id), label: labelOf(item.providerCode) + " / " + item.displayName };
  }));
  return '<div class="form-grid send-form">' +
    select("emailSendConfigId", "通道", options, "", { required: false }) +
    input("emailSendTo", "收件邮箱", "user@example.com") +
    input("emailSendSubject", "主题", "懒一夕测试邮件") +
    checkbox("emailSendHtml", "HTML 邮件", false) +
    textarea("emailSendContent", "邮件内容", "这是一封来自懒一夕的测试邮件。") +
    '<div class="form-actions"><button type="button" onclick="sendEmailMessage()">发送邮件</button></div>' +
    '</div>';
}

function applyNotificationConfigFilter(type) {
  var viewKey = notificationViewKey(type);
  var prefix = notificationPrefix(type);
  setFilters(viewKey, {
    providerCode: $(prefix + "ProviderFilter").value,
    status: $(prefix + "StatusFilter").value
  });
  if (type === "SMS") renderSmsConfigs(0); else renderEmailConfigs(0);
}

function openNotificationConfigDetail(id) {
  api("/admin/api/notification-configs/" + id).then(function (item) {
    openModal("通知配置详情", detailList(notificationDetailFields(item)),
      '<button type="button" onclick="openNotificationConfigEdit(' + id + ')">编辑</button>' +
      '<button class="danger" type="button" onclick="deleteNotificationConfig(' + id + ', \'' + item.channelType + '\')">删除</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function openNotificationConfigEdit(id) {
  api("/admin/api/notification-configs/" + id).then(function (item) {
    var footer = '';
    if (item.channelType === "SMS") {
      footer += '<button class="secondary" type="button" onclick="openSmsSendCodeModal(' + id + ')">测试</button>';
    }
    footer += '<button class="danger" type="button" onclick="deleteNotificationConfig(' + id + ', \'' + item.channelType + '\')">删除</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="saveNotificationConfigEdit(' + id + ', \'' + item.channelType + '\')">保存</button>';
    openModal("编辑通知配置", renderNotificationEditFields(item), footer);
    bindNotificationEditProvider(item);
  }).catch(function (err) { toast(err.message); });
}

function saveNotificationConfigEdit(id, type) {
  api("/admin/api/notification-configs/" + id, {
    method: "PUT",
    body: Object.assign({ mergeCredentials: true }, notificationBody(type, "notifyEdit"))
  }).then(function () {
    toast("通知配置已更新");
    closeModal();
    if (type === "SMS") renderSmsConfigs(currentPage("smsConfigs")); else renderEmailConfigs(currentPage("emailConfigs"));
  }).catch(function (err) { toast(err.message); });
}

function toggleNotificationConfig(id, status) {
  api("/admin/api/notification-configs/" + id + "/status", {
    method: "PATCH",
    body: { status: status === "ENABLED" ? "DISABLED" : "ENABLED" }
  }).then(function () {
    toast("通知配置状态已更新");
    renderCurrent();
  }).catch(function (err) { toast(err.message); });
}

function deleteNotificationConfig(id, type) {
  if (!confirm("确定删除这个通知配置？")) return;
  api("/admin/api/notification-configs/" + id, { method: "DELETE" }).then(function () {
    toast("通知配置已删除");
    closeModal();
    if (type === "SMS") renderSmsConfigs(currentPage("smsConfigs")); else renderEmailConfigs(currentPage("emailConfigs"));
  }).catch(function (err) { toast(err.message); });
}

function openEmailSendModal() {
  api("/admin/api/notification-configs?channelType=EMAIL&page=0&size=100").then(function (data) {
    var rows = pageContent(data);
    openModal("发送测试邮件", renderEmailSendPanel(rows),
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="sendEmailMessage()">发送</button>');
  }).catch(function (err) { toast(err.message); });
}

function sendEmailMessage() {
  api("/admin/api/notification-configs/email/send", {
    method: "POST",
    body: {
      configId: $("emailSendConfigId").value ? Number($("emailSendConfigId").value) : null,
      to: $("emailSendTo").value,
      subject: $("emailSendSubject").value,
      content: $("emailSendContent").value,
      html: $("emailSendHtml").checked
    }
  }).then(function (data) {
    toast(data.message || "邮件已发送");
    closeModal();
  }).catch(function (err) { toast(err.message); });
}

var productTradeTypes = {
  VIP: { label: "订阅制", example: "例如：订阅会员", tooltip: "按方案时长开通，可手动续费。" },
  PERMANENT_ACCESS: { label: "买断制", example: "例如：永久会员", tooltip: "一次付款，获得永久使用权益。" },
  AI_CREDITS: { label: "AI点数", example: "例如：AI 点数包", tooltip: "付款确认后，按方案发放指定数量的 AI 点数。" },
  METERED_RECHARGE: { label: "按量充值", example: "例如：空间容量", tooltip: "预留类型，暂不在商城出售。" },
  OTHER: { label: "一次性购买", example: "例如：文档模板包", tooltip: "按单购买，由商家交付对应商品或服务。" }
};
function productTradeTypeOptions() {
  return Object.keys(productTradeTypes).map(function (type) {
    return { value: type, label: productTradeTypes[type].label };
  });
}
var manualProductCategories = [
  { value: "OTHER", label: "通用商品" },
  { value: "FEATURE", label: "功能商品" }
];
var pointValidityUnits = {
  PERMANENT: "永久", APP: "继承 APP", YEAR: "年", MONTH: "月", WEEK: "周", DAY: "日", HOUR: "小时"
};

function productGroupField(id, product) {
  return input(id, "购买页分组", product.displayGroup, {
    required: false, tooltip: "同一 APP 下分组名称相同的商品会一起展示。留空按商品类型分组。"
  }) + '<datalist id="' + id + 'Suggestions"></datalist>';
}

function bindProductGroups(id, rows) {
  var field = $(id);
  field.maxLength = 64;
  field.setAttribute("list", id + "Suggestions");
  var groups = Array.from(new Set(rows.map(function (row) { return row.displayGroup; }).filter(Boolean)));
  $(id + "Suggestions").replaceChildren.apply($(id + "Suggestions"), groups.map(function (group) {
    return new Option(group, group);
  }));
}

function pointValidityFields(prefix, item, plan) {
  var options = Object.keys(pointValidityUnits).map(function (unit) {
    return { value: unit, label: pointValidityUnits[unit] };
  });
  if (plan) options.unshift({ value: "PRODUCT", label: "继承商品" });
  return formSection(plan ? "点数有效期" : "点数有效期默认值",
    select(prefix + "ValidityUnit", "单位", options, item.pointValidityUnit || (plan ? "PRODUCT" : "APP")) +
    input(prefix + "ValidityAmount", "时长", item.pointValidityAmount, { type: "number", required: false }),
  "form-options");
}

function bindPointValidity(prefix) {
  var unit = $(prefix + "ValidityUnit");
  var amount = $(prefix + "ValidityAmount");
  if (!unit) return;
  amount.min = "1";
  amount.max = "2147483647";
  unit.onchange = function () {
    amount.disabled = unit.disabled || ["PERMANENT", "APP", "PRODUCT"].includes(unit.value);
    amount.required = !amount.disabled;
    amount.closest("label").classList.toggle("hidden", amount.disabled);
  };
  unit.onchange();
}

function readPointValidity(prefix) {
  var unit = $(prefix + "ValidityUnit");
  if (!unit) return {};
  var amount = $(prefix + "ValidityAmount");
  if (!amount.disabled && (!Number.isInteger(amount.valueAsNumber) || !amount.reportValidity())) {
    amount.reportValidity();
    throw new Error("请输入正整数时长");
  }
  return { pointValidityUnit: unit.value, pointValidityAmount: amount.disabled ? null : amount.valueAsNumber };
}

function purchaseLimitField(id, item, plan) {
  return input(id, "每账号限购次数", item.purchaseLimit, {
    type: "number", required: false, tooltip: plan ? "只累计此方案，留空不限。" : "累计本商品下所有方案，留空不限。"
  });
}

function readPurchaseLimit(id) {
  var field = $(id);
  if (!field.value && !field.validity.badInput) return null;
  var value = field.valueAsNumber;
  if (!Number.isInteger(value) || value < 1 || value > 2147483647) {
    field.focus();
    throw new Error("限购次数须为正整数，或留空");
  }
  return value;
}

function productTradeType(type) {
  return type === "FEATURE" ? "OTHER" : type;
}

var productListRevision = 0;

function renderProducts() {
  var target = $("products");
  var current = queryFilters("products").appId || "";
  var revision = ++productListRevision;
  function isCurrent() {
    return target && target.isConnected && productListRevision === revision && (queryFilters("products").appId || "") === current;
  }
  return api("/admin/api/products?appId=" + encodeURIComponent(current)).then(async function (rows) {
    if (!isCurrent()) return;
    rows = rows || [];
    if (rows.some(function (row) { return row.planCount == null; })) {
      await Promise.all([
        api("/admin/api/apps").then(function (apps) {
          var names = new Map(apps.map(function (app) { return [app.appId, app.appName]; }));
          rows.forEach(function (row) { row.appName = row.appName || names.get(row.appId); });
        }).catch(function () {}),
        fillLegacyProductPlanCounts(rows, isCurrent)
      ]);
    }
    if (!isCurrent()) return;
    target.innerHTML = panelTitleActions("商品列表",
      '<button type="button" onclick="openProductCreate()">新建商品</button>') +
      table([
        { title: "APP", render: function (r) { return escapeHtml(r.appName || "名称不可用"); } },
        { title: "商品名称", render: function (r) { return escapeHtml(r.productName || "—"); } },
        { title: "商品类型", render: function (r) {
          return escapeHtml(productTradeTypes[productTradeType(r.productType)]?.label || "—");
        } },
        { title: "购买页分组", render: function (r) { return escapeHtml(r.displayGroup || "自动"); } },
        { title: "方案数", render: function (r) { return r.planCount == null ? "读取失败" : escapeHtml(r.planCount); } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        { title: "操作", render: function (r) { return '<div class="actions"><button class="small" onclick="openProductDetail(' + r.id + ')">编辑</button><button class="small" onclick="openPlanCreate(' + r.id + ')">新增方案</button></div>'; } }
      ], rows) + '</div>';
  });
}

async function fillLegacyProductPlanCounts(rows, isCurrent) {
  var missing = rows.filter(function (row) { return row.planCount == null; });
  for (var offset = 0; offset < missing.length && isCurrent(); offset += 6) {
    await Promise.all(missing.slice(offset, offset + 6).map(function (row) {
      return api("/admin/api/products/" + row.id).then(function (detail) {
        if (Array.isArray(detail.plans)) row.planCount = detail.plans.length;
      }).catch(function () {});
    }));
  }
}

function productAppOptions(apps) {
  return apps.map(function (app) { return { value: app.appId, label: app.appName + " / " + app.appId }; });
}

function isMemberProduct(type) {
  return type === "VIP" || type === "PERMANENT_ACCESS";
}

function nextCopyCode(code, existingCodes) {
  var base = Array.from(code.replace(/_\d+$/, "") || code);
  var used = new Set(existingCodes.map(function (value) { return value.toLowerCase(); }));
  for (var index = 1; ; index++) {
    var suffix = "_" + index;
    var candidate = base.slice(0, 64 - suffix.length).join("") + suffix;
    if (!used.has(candidate.toLowerCase())) return candidate;
  }
}

function openProductCopy(id) {
  api("/admin/api/products/" + id).then(function (detail) {
    return openProductCreate(detail.product);
  }).catch(function (err) { toast(err.message); });
}

function openProductCreate(source) {
  var appId = source ? source.appId : queryFilters("products").appId;
  return loadApps().then(function (apps) {
    var product = source || { productType: "VIP" };
    var suggestedCode = "";
    var basic = formSection("商品信息",
      input("productName", "商品名称", product.productName) +
      select("productType", "商品类型", productTradeTypeOptions(), productTradeType(product.productType)) +
      select("productManualCategory", "商品分类", manualProductCategories, product.productType === "FEATURE" ? "FEATURE" : "OTHER") +
      select("productAppId", "APP", productAppOptions(apps), appId || (apps[0] && apps[0].appId) || "") +
      productGroupField("productDisplayGroup", product) +
      purchaseLimitField("productPurchaseLimit", product, false) +
      input("productCode", "商品编码", "", { required: false, hint: "留空自动生成，供后台和旧版接口识别。" }) +
      input("productSubtypeId", "子类型 ID", "", { required: false, type: "number", hint: "用于区分同类商品。留空自动分配。" }) +
      input("productMembershipLevel", "会员等级", product.membershipLevel || 1, "number") +
      input("productSort", "排序", String(product.sortOrder || 0), "number"));
    var description = formSection("对外展示",
      textarea("productDesc", "描述", product.description, { required: false }) +
      textarea("productBenefits", "权益说明", product.benefitsText, {
        required: false, tooltip: "支持 Markdown，可用「# 标题」或「**粗体**」排版。"
      }));
    openModal(source ? "复制商品" : "新建商品", '<div class="form-stack">' +
      basic + description + '<div id="productPointValidity">' + pointValidityFields("product", product, false) + '</div>' +
      productPointBenefits(product.pointBenefits) + '</div>',
    '<button class="secondary" type="button" onclick="closeModal()">取消</button><button id="saveProductCreateButton" type="button" onclick="saveProductCreate()">保存</button>');
    $("productName").required = true;
    $("productName").maxLength = 128;
    bindPointValidity("product");
    bindProductGroups("productDisplayGroup", []);
    var updateProductFields = function () {
      var appControl = $("productAppId");
      var typeControl = $("productType");
      var category = $("productManualCategory");
      var subtype = $("productSubtypeId");
      var code = $("productCode");
      var appId = appControl.value;
      var tradeType = typeControl.value;
      var trade = productTradeTypes[tradeType];
      var type = selectedProductType();
      $("productName").placeholder = trade.example;
      typeControl.closest("label").querySelector(".field-label-text").title = trade.tooltip;
      category.closest("label").classList.toggle("hidden", tradeType !== "OTHER");
      $("productPointBenefits").classList.toggle("hidden", !isMemberProduct(type));
      $("productPointValidity").classList.toggle("hidden", type !== "AI_CREDITS");
      $("productMembershipLevel").closest("label").classList.toggle("hidden", !isMemberProduct(type));
      subtype.placeholder = "";
      if (source && code.value === suggestedCode) {
        code.value = "";
        suggestedCode = "";
      }
      if (!appId) return;
      api("/admin/api/products?appId=" + encodeURIComponent(appId)).then(function (rows) {
        if (!subtype.isConnected || appControl.value !== appId || selectedProductType() !== type) return;
        var last = rows.reduce(function (max, row) {
          return row.productType === type && row.subtypeId != null ? Math.max(max, row.subtypeId) : max;
        }, -1);
        subtype.placeholder = String(last + 1);
        bindProductGroups("productDisplayGroup", rows);
        if (source && code.value === suggestedCode) {
          suggestedCode = nextCopyCode(source.productCode, rows.map(function (row) { return row.productCode; }));
          code.value = suggestedCode;
        }
      }).catch(function (err) { toast(err.message); });
    };
    $("productType").onchange = updateProductFields;
    $("productManualCategory").onchange = updateProductFields;
    $("productAppId").onchange = updateProductFields;
    updateProductFields();
    if (source) $("productAppId").disabled = false;
  }).catch(function (err) { toast(err.message); });
}

function selectedProductType(tradeId, categoryId) {
  var tradeType = $(tradeId || "productType").value;
  return tradeType === "OTHER" ? $(categoryId || "productManualCategory").value : tradeType;
}

function saveProductCreate() {
  var button = $("saveProductCreateButton");
  var appId = $("productAppId").value;
  var productType = selectedProductType();
  var name = $("productName");
  if (!name.value.trim()) {
    name.focus();
    toast("请输入商品名称");
    return;
  }
  if (!name.reportValidity()) return;
  var benefits;
  var membershipLevel;
  var validity;
  var purchaseLimit;
  try {
    if (isMemberProduct(productType)) {
      benefits = readPointBenefits("productBenefit", false);
      membershipLevel = readProductMembershipLevel("productMembershipLevel");
    }
    var subtype = readProductSubtype("productSubtypeId");
    purchaseLimit = readPurchaseLimit("productPurchaseLimit");
    validity = productType === "AI_CREDITS" ? readPointValidity("product") : {};
  } catch (err) { toast(err.message); return; }
  button.disabled = true;
  api("/admin/api/products", { method: "POST", body: Object.assign({
    appId: appId,
    productCode: $("productCode").value,
    productName: name.value.trim(),
    productType: productType,
    subtypeId: subtype,
    displayGroup: $("productDisplayGroup").value.trim(),
    purchaseLimit: purchaseLimit,
    membershipLevel: membershipLevel,
    description: $("productDesc").value,
    benefitsText: $("productBenefits").value,
    sortOrder: Number($("productSort").value || 0),
    pointBenefits: benefits
  }, validity) }).then(function () {
    if (button.isConnected) closeModal();
    toast("商品已保存");
    if (state.view === "commerce" && state.commerceTab === "products") {
      return renderProducts().catch(function (err) { toast("商品已保存，列表刷新失败：" + err.message); });
    }
  }).catch(function (err) { toast(err.message); })
    .finally(function () { button.disabled = false; });
}

function readProductSubtype(id) {
  var control = $(id);
  if (control.disabled || (!control.value && !control.validity.badInput)) return null;
  var value = control.valueAsNumber;
  if (!Number.isInteger(value) || value < 0 || value > 2147483647) throw new Error("子类型 ID 必须为 0 至 2147483647 的整数");
  return value;
}

function readProductMembershipLevel(id) {
  var field = $(id);
  if (!field) return undefined;
  var level = field.valueAsNumber;
  if (!Number.isInteger(level) || level < 1 || level > 100) {
    field.focus();
    throw new Error("会员等级须为 1 至 100 的整数");
  }
  return level;
}

function accountPurchasePreviewUrl(appId, pageId) {
  return "/account-purchase/index.html?preview=1&appId=" + encodeURIComponent(appId).replace(/'/g, "%27") +
    (pageId == null ? "" : "&pageId=" + encodeURIComponent(pageId));
}

function openProductDetail(id) {
  return Promise.all([api("/admin/api/products/" + id), api("/admin/api/apps")]).then(function (results) {
    var data = results[0];
    var product = data.product || {};
    var purchaseNotice = '<div id="pointPurchaseNotice" class="field-note" hidden>商城暂不展示此商品。所属 APP 尚未开放点数购买。</div>';
    var canEditIdentity = data.identityLocked === false;
    var lockedHint = "商品已有订单（含待付款），该字段已锁定。";
    var appTooltip = data.appTransferAllowed === true ? "更换 APP 时，子类型 ID 留空可自动分配。" :
      data.identityLocked ? lockedHint : "更换 APP 前需解除购买页默认商品或旧套餐的关联。";
    var basic = formSection("商品信息",
      input("editProductName", "商品名称", product.productName || "") +
      select("editProductAppId", "APP", productAppOptions(results[1]), product.appId, { tooltip: appTooltip }) +
      productGroupField("editProductDisplayGroup", product) +
      purchaseLimitField("editProductPurchaseLimit", product, false) +
      select("editProductType", "商品类型", productTradeTypeOptions(), productTradeType(product.productType)) +
      select("editProductCategory", "商品分类", manualProductCategories, product.productType === "FEATURE" ? "FEATURE" : "OTHER") +
      input("editProductCode", "商品编码", product.productCode || "", {
        tooltip: canEditIdentity ? "修改后会同步购买页的默认商品设置。请同步更新外部链接。" : lockedHint
      }) +
      input("editProductSubtypeId", "子类型 ID", product.subtypeId == null ? "" : String(product.subtypeId), { required: false, type: "number" }) +
      input("editProductMembershipLevel", "会员等级", product.membershipLevel || 1, "number") +
      input("editProductSort", "排序", product.sortOrder || 0, "number"));
    var description = formSection("对外展示",
      textarea("editProductDesc", "描述", product.description || "", { required: false }) +
      textarea("editProductBenefits", "权益说明", product.benefitsText || "", {
        required: false, tooltip: "支持 Markdown，可用「# 标题」或「**粗体**」排版。"
      }));
    openModal("编辑商品", purchaseNotice + '<form id="editProductForm" class="form-stack">' +
      basic + description + '<div id="editProductPointValidity">' + pointValidityFields("editProduct", product, false) + '</div>' +
      productPointBenefits(product.pointBenefits) + '</form>' +
      sectionBlock("方案", productPlansTable(product, data.plans || [])), '<button class="danger" type="button" onclick="confirmCatalogDelete(' + product.id + ',null)">删除商品</button>' +
      catalogStatusButton(product.id, null, product.status) +
      '<button class="secondary" type="button" onclick="window.open(\'' + accountPurchasePreviewUrl(product.appId) + '\', \'_blank\', \'noopener\')">预览</button><button class="secondary" type="button" onclick="openProductCopy(' + product.id + ')">复制商品</button><button class="secondary" type="button" onclick="openPlanCreate(' + product.id + ')">新增方案</button><button class="secondary" type="button" onclick="closeModal()">关闭</button><button id="saveProductEditButton" type="submit" form="editProductForm">保存商品</button>');
    var code = $("editProductCode");
    var type = $("editProductType");
    var categoryField = $("editProductCategory");
    var app = $("editProductAppId");
    var pointPurchaseNotice = $("pointPurchaseNotice");
    var subtype = $("editProductSubtypeId");
    app.required = true;
    app.disabled = app.disabled || data.appTransferAllowed !== true;
    code.required = canEditIdentity;
    code.maxLength = 64;
    [code, type, categoryField, subtype].forEach(function (field) {
      field.disabled = !canEditIdentity;
      if (!canEditIdentity) field.closest("label").title = lockedHint;
    });
    bindPointValidity("editProduct");
    bindProductGroups("editProductDisplayGroup", []);
    app.onchange = function () {
      updateFields(true);
      updateGroups();
    };
    type.onchange = categoryField.onchange = function () { updateFields(true); };
    function updateFields(resetSubtype) {
      var selected = selectedProductType("editProductType", "editProductCategory");
      var member = isMemberProduct(selected);
      var points = selected === "AI_CREDITS";
      var level = $("editProductMembershipLevel");
      type.closest("label").querySelector(".field-label-text").title = canEditIdentity
        ? productTradeTypes[type.value].tooltip : lockedHint;
      categoryField.closest("label").classList.toggle("hidden", type.value !== "OTHER");
      level.closest("label").classList.toggle("hidden", !member);
      level.required = member;
      var benefits = $("productPointBenefits");
      benefits.classList.toggle("hidden", !member);
      benefits.querySelectorAll("input").forEach(function (field) { field.disabled = !member; });
      $("editProductPointValidity").classList.toggle("hidden", !points);
      $("editProductValidityUnit").disabled = !points;
      $("editProductValidityUnit").onchange();
      var selectedApp = results[1].find(function (item) { return item.appId === app.value; });
      pointPurchaseNotice.hidden = !points || selectedApp?.pointsPurchaseEnabled !== false;
      if (resetSubtype) {
        var original = app.value === product.appId && selected === product.productType;
        subtype.value = original && product.subtypeId != null ? String(product.subtypeId) : "";
        subtype.placeholder = original ? "" : "留空自动分配";
      }
    }
    function updateGroups() {
      var appId = app.value;
      bindProductGroups("editProductDisplayGroup", []);
      api("/admin/api/products?appId=" + encodeURIComponent(appId)).then(function (rows) {
        if (app.isConnected && app.value === appId) bindProductGroups("editProductDisplayGroup", rows);
      }).catch(function () {});
    }
    updateFields(false);
    updateGroups();
    $("editProductName").required = true;
    $("editProductName").maxLength = 128;
    $("editProductForm").onsubmit = function (event) { event.preventDefault(); saveProductEdit(product.id); };
  }).catch(function (err) { toast(err.message); });
}

function productPlansTable(product, plans) {
  var columns = [
    { title: "方案名称", render: function (r) { return escapeHtml(r.planName || "—"); } },
    { title: "售价（元）", render: function (r) { return formatMoney(r.priceCents); } },
    { title: "原价（元）", render: function (r) { return formatMoney(r.originalPriceCents); } }
  ];
  if (isMemberProduct(product.productType)) {
    columns.push({ title: "有效期", render: function (r) {
      if (product.productType === "PERMANENT_ACCESS") return "永久";
      return [r.durationMonths > 0 ? r.durationMonths + " 个月" : "",
        r.durationDays > 0 ? r.durationDays + " 天" : ""].filter(Boolean).join(" ") || "—";
    } });
  }
  if (product.productType === "AI_CREDITS") columns.push({ title: "AI点数", key: "creditAmount" },
    { title: "有效期", render: function (r) {
      var unit = r.pointValidityUnit || "PRODUCT";
      return escapeHtml(unit === "PRODUCT" ? "继承商品" :
        [r.pointValidityAmount, pointValidityUnits[unit]].filter(Boolean).join(" "));
    } });
  columns.push({ title: "限购", render: function (r) { return r.purchaseLimit == null ? "不限" : escapeHtml(r.purchaseLimit + " 次"); } },
    { title: "排序", key: "sortOrder" },
    { title: "状态", render: function (r) { return badge(r.status); } },
    { title: "操作", render: function (r) {
      return '<button class="small" onclick="openPlanEdit(' + product.id + ',' + r.id + ')">编辑</button>';
    } });
  return table(columns, plans);
}

function saveProductEdit(productId) {
  var button = $("saveProductEditButton");
  if (button.disabled) return;
  var benefits;
  var membershipLevel;
  var validity;
  var purchaseLimit;
  var type = selectedProductType("editProductType", "editProductCategory");
  try {
    if (isMemberProduct(type)) {
      benefits = readPointBenefits("productBenefit", false);
      membershipLevel = readProductMembershipLevel("editProductMembershipLevel");
    }
    var subtype = readProductSubtype("editProductSubtypeId");
    purchaseLimit = readPurchaseLimit("editProductPurchaseLimit");
    if (type === "AI_CREDITS") validity = readPointValidity("editProduct");
  } catch (err) { toast(err.message); return; }
  button.disabled = true;
  api("/admin/api/products/" + productId, { method: "PUT", body: Object.assign({
    appId: $("editProductAppId").disabled ? undefined : $("editProductAppId").value,
    productType: $("editProductType").disabled ? undefined : type,
    productCode: $("editProductCode").disabled ? undefined : $("editProductCode").value.trim(),
    productName: $("editProductName").value,
    description: $("editProductDesc").value,
    benefitsText: $("editProductBenefits").value,
    sortOrder: Number($("editProductSort").value || 0),
    subtypeId: subtype,
    displayGroup: $("editProductDisplayGroup").value.trim(),
    purchaseLimit: purchaseLimit,
    membershipLevel: membershipLevel,
    pointBenefits: benefits
  }, validity) }).then(function () {
    toast("商品已更新");
    if (state.view === "commerce" && state.commerceTab === "products") renderProducts().catch(function (err) { toast(err.message); });
    if (button.isConnected) return openProductDetail(productId);
  }).catch(function (err) { toast(err.message); }).finally(function () { button.disabled = false; });
}

function openPlanCopy(productId, planId) {
  api("/admin/api/products/" + productId).then(function (detail) {
    var source = findById(detail.plans, planId);
    if (!source) throw new Error("方案不存在");
    var code = nextCopyCode(source.planCode, detail.plans.map(function (plan) { return plan.planCode; }));
    openPlanCreate(productId, source, code, detail);
  }).catch(function (err) { toast(err.message); });
}

function openPlanCreate(productId, source, copyCode, detail) {
  if (!detail) {
    return api("/admin/api/products/" + productId).then(function (detail) {
      openPlanCreate(productId, source, copyCode, detail);
    }).catch(function (err) { toast(err.message); });
  }
  var productType = detail.product.productType;
  var permanent = productType === "PERMANENT_ACCESS";
  var plan = source || {
    planName: permanent ? "永久授权" : productType === "VIP" ? "月度会员" : "",
    priceCents: 990,
    durationMonths: 1
  };
  var code = copyCode || (permanent ? "permanent" : productType === "VIP" ? "vip_month" : "default");
  openSubModal(source ? "复制方案" : "新建方案", planForm(plan, productType, code),
    '<button class="secondary" type="button" onclick="closeSubModal()">取消</button>' + planSaveButton());
  bindPlanForm(productType, productId, "/admin/api/products/" + productId + "/plans", "POST", planPriceBase(detail.plans), {
    legacyPackageId: plan.legacyPackageId
  });
}

function planPriceBase(plans, excludedId) {
  return (plans || []).filter(function (plan) { return plan.durationMonths === 1 && plan.id !== excludedId; })
    .sort(function (a, b) {
      return String(a.createdAt || "").localeCompare(String(b.createdAt || "")) || a.id - b.id;
    })[0];
}

function planPriceField(id, label, value, required, autoEnabled, autoChecked) {
  var field = input(id, label, yuanInputFromCents(value), { type: "number", step: "0.01", required: required });
  if (!autoEnabled) return field;
  return '<div class="plan-price-field">' + field +
    '<label class="plan-auto-price"><input id="' + id + 'Auto" type="checkbox" aria-label="' +
    escapeAttr(label + "自动定价") + '"' + (autoChecked ? ' checked' : '') + '> 自动</label></div>';
}

function planForm(plan, productType, code) {
  var monthly = productType === "VIP";
  var body = formSection("基本信息",
    input("planName", "方案名称", plan.planName) +
    (code === undefined ? "" : input("planCode", "方案编码", code))) +
    formSection("价格（元）",
      planPriceField("planPrice", "售价", plan.priceCents, true, monthly, plan.autoPrice) +
      planPriceField("planOriginPrice", "原价", plan.originalPriceCents, false, monthly, plan.autoOriginalPrice),
      monthly ? "" : "form-options");
  if (productType === "VIP") {
    body += formSection("有效期",
      input("planMonths", "月数", String(plan.durationMonths || 0), { type: "number" }) +
      input("planDays", "天数", plan.durationDays || "", { required: false, type: "number" }), "form-options");
  }
  if (productType === "AI_CREDITS") {
    body += formSection("AI点数", input("planCredits", "AI点数", plan.creditAmount, "number")) +
      pointValidityFields("plan", plan, true);
  }
  body += formSection("对外展示",
    input("planBadge", "标签", plan.badgeText, { required: false }) +
    input("planSort", "排序", String(plan.sortOrder || 0), { type: "number", required: false, tooltip: "数值越小越靠前，相同数值按添加时间先后排列" }) +
    textarea("planBenefits", "方案权益", plan.benefitsText, { required: false })) +
    formSection("购买限制", purchaseLimitField("planPurchaseLimit", plan, true));
  return '<form id="productPlanForm" class="form-stack">' + body + '</form>';
}

function planSaveButton() {
  return '<button id="saveProductPlanButton" type="submit" form="productPlanForm">保存</button>';
}

function planNumber(id) {
  var control = $(id);
  return control && control.value ? control.valueAsNumber : null;
}

function bindPlanForm(productType, productId, url, method, base, extra) {
  var form = $("productPlanForm");
  $("planName").required = true;
  var code = $("planCode");
  if (code) {
    code.required = !code.disabled;
    code.maxLength = 64;
  }
  $("planPrice").required = true;
  $("planBadge").maxLength = 64;
  ["planPrice", "planOriginPrice"].forEach(function (id) {
    $(id).min = "0";
    $(id).max = "21474836.47";
  });
  if ($("planMonths")) {
    $("planMonths").required = true;
    $("planMonths").min = "0";
    $("planMonths").max = "120";
    bindAutomaticPlanPrices(base);
  }
  ["planDays", "planCredits"].forEach(function (id) {
    var field = $(id);
    if (field) {
      field.min = id === "planDays" ? "0" : "1";
      field.max = "2147483647";
    }
  });
  if ($("planCredits")) $("planCredits").required = true;
  bindPointValidity("plan");

  form.onsubmit = function (event) {
    event.preventDefault();
    var button = $("saveProductPlanButton");
    if (button.disabled) return;
    var months = planNumber("planMonths");
    var days = planNumber("planDays");
    var purchaseLimit;
    try { purchaseLimit = readPurchaseLimit("planPurchaseLimit"); }
    catch (err) { toast(err.message); return; }
    if (productType === "VIP" && months === 0 && !days) {
      toast("月数为 0 时，天数须大于 0");
      $("planDays").focus();
      return;
    }
    var body = Object.assign({
      planName: $("planName").value,
      priceCents: centsFromYuanInput($("planPrice").value),
      originalPriceCents: centsFromYuanInput($("planOriginPrice").value),
      durationDays: days,
      durationMonths: months,
      creditAmount: planNumber("planCredits"),
      purchaseLimit: purchaseLimit,
      badgeText: $("planBadge").value,
      benefitsText: $("planBenefits").value,
      sortOrder: planNumber("planSort") || 0
    }, extra, readPointValidity("plan"));
    if (productType === "VIP") {
      body.autoPrice = !$("planPriceAuto").disabled && $("planPriceAuto").checked;
      body.autoOriginalPrice = !$("planOriginPriceAuto").disabled && $("planOriginPriceAuto").checked;
    }
    if (code && !code.disabled) body.planCode = code.value.trim();
    button.disabled = true;
    api(url, { method: method, body: body }).then(function () {
      toast("方案已保存");
      if (method === "POST" && state.view === "commerce" && state.commerceTab === "products") {
        renderProducts().catch(function (err) { toast(err.message); });
      }
      if (form.isConnected) closeSubModalToProduct(productId);
    }).catch(function (err) { toast(err.message); })
      .finally(function () { button.disabled = false; });
  };
}

function bindAutomaticPlanPrices(base) {
  var monthsField = $("planMonths");
  var controls = [
    { amount: $("planPrice"), auto: $("planPriceAuto"), cents: base && base.priceCents },
    { amount: $("planOriginPrice"), auto: $("planOriginPriceAuto"), cents: base && base.originalPriceCents }
  ];
  function update() {
    var months = monthsField.valueAsNumber;
    var enabled = !!base && Number.isInteger(months) && months > 1 && months <= 120;
    var exceedsLimit = false;
    controls.forEach(function (control) {
      control.auto.disabled = !enabled;
      control.amount.readOnly = enabled && control.auto.checked;
      if (!control.amount.readOnly) return;
      var cents = control.cents == null ? null : control.cents * months;
      if (cents != null && (cents < 0 || cents > 2147483647)) {
        exceedsLimit = true;
        return;
      }
      control.amount.value = yuanInputFromCents(cents);
    });
    monthsField.setCustomValidity(exceedsLimit ? "自动定价金额超出允许范围" : "");
  }
  monthsField.addEventListener("input", update);
  controls.forEach(function (control) { control.auto.addEventListener("change", update); });
  update();
}

function renderPurchasePages() {
  return loadApps().then(function () {
    var current = queryFilters("purchasePages").appId || "";
    return api("/admin/api/purchase-pages?appId=" + encodeURIComponent(current)).then(function (rows) {
      $("purchasePages").innerHTML = panelTitleActions("购买页列表", '<button type="button" onclick="openPurchasePageCreate()">新建购买页</button>') +
        table([
          { title: "APP", key: "appId" },
          { title: "Slug", key: "pageSlug" },
          { title: "标题", key: "title" },
          { title: "布局", key: "layoutType" },
          { title: "状态", render: function (r) { return badge(r.status); } },
          { title: "操作", render: function (r) { return '<div class="actions"><button class="small" onclick="openPurchasePageDetail(' + r.id + ')">详情</button><button class="small" onclick="window.open(\'' + accountPurchasePreviewUrl(r.appId, r.id) + '\', \'_blank\', \'noopener\')">预览</button></div>'; } }
        ], rows || []) + '</div>';
    });
  });
}

function purchasePageForm(item, appOptions) {
  item = item || {};
  return '<div class="form-grid">' +
    select("pageAppId", "APP", appOptions, item.appId || (appOptions[0] && appOptions[0].value) || "") +
    input("pageSlug", "页面标识", item.pageSlug || "vip") +
    input("pageTitleInput", "标题", item.title || "开通会员") +
    input("pageSubtitle", "副标题", item.subtitle || "选择最适合你的方案", { required: false }) +
    select("pageLayout", "布局", [optionOf("CARD_GRID"), optionOf("SPLIT_HERO"), optionOf("COMPACT")], item.layoutType || "CARD_GRID") +
    input("pageDefaultProductCode", "默认商品编码", item.defaultProductCode || "vip", { required: false }) +
    input("pageDefaultPlanCode", "默认方案编码", item.defaultPlanCode || "", { required: false }) +
    select("pageDefaultPayChannel", "默认支付方式", [optionOf("ALIPAY"), optionOf("WECHAT"), optionOf("AGGREGATE")], item.defaultPayChannel || "ALIPAY") +
    textarea("pageTheme", "主题 JSON", item.themeJson || '{"primaryColor":"#4f46e5"}', { required: false }) +
    textarea("pageContentJson", "内容 JSON", item.contentJson || '{"products":["vip"]}', { required: false }) +
    '</div>';
}

function purchasePageBody() {
  return {
    appId: $("pageAppId").value,
    pageSlug: $("pageSlug").value,
    title: $("pageTitleInput").value,
    subtitle: $("pageSubtitle").value,
    layoutType: $("pageLayout").value,
    themeJson: $("pageTheme").value,
    contentJson: $("pageContentJson").value,
    defaultProductCode: $("pageDefaultProductCode").value,
    defaultPlanCode: $("pageDefaultPlanCode").value,
    defaultPayChannel: $("pageDefaultPayChannel").value
  };
}

function openPurchasePageCreate() {
  loadApps().then(function (apps) {
    var appOptions = apps.map(function (a) { return { value: a.appId, label: a.appId + " / " + a.appName }; });
    openModal("新建购买页", purchasePageForm({appId: state.appScope}, appOptions), '<button class="secondary" type="button" onclick="closeModal()">取消</button><button type="button" onclick="savePurchasePageCreate()">创建</button>');
  });
}

function savePurchasePageCreate() {
  api("/admin/api/purchase-pages", { method: "POST", body: purchasePageBody() }).then(function () { closeModal(); renderPurchasePages(); }).catch(function (err) { toast(err.message); });
}

function openPurchasePageDetail(id) {
  api("/admin/api/purchase-pages/" + id).then(function (item) {
    var appOptions = [{ value: item.appId, label: item.appId + " / 当前 APP" }];
    var published = item.status === "PUBLISHED";
    var action = '<button type="button" class="secondary" onclick="setPurchasePublication(' + item.id + ',' + !published + ')">' + (published ? '下架购买页' : '发布购买页') + '</button>';
    openModal("编辑购买页", purchasePageForm(item, appOptions), action + '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(location.origin + accountPurchasePreviewUrl(item.appId, item.id)) + '\')">复制预览地址</button><button class="secondary" type="button" onclick="window.open(\'' + accountPurchasePreviewUrl(item.appId, item.id) + '\', \'_blank\', \'noopener\')">打开预览</button><button type="button" onclick="savePurchasePageEdit(' + item.id + ')">保存</button><button class="secondary" type="button" onclick="closeModal()">关闭</button>');
    var app = $("pageAppId"); if (app) app.disabled = true;
    var slug = $("pageSlug"); if (slug) slug.disabled = true;
  }).catch(function (err) { toast(err.message); });
}

function setPurchasePublication(id, publish) {
  if (!window.confirm(publish ? "确认向公众发布已保存的购买页？" : "确认下架此购买页？")) return;
  api("/admin/api/purchase-pages/" + id + "/status", { method: "PATCH", body: {status: publish ? "PUBLISHED" : "DISABLED"} })
    .then(function () { closeModal(); renderPurchasePages(); }).catch(function (err) { toast(err.message); });
}

function savePurchasePageEdit(id) {
  api("/admin/api/purchase-pages/" + id, { method: "PUT", body: purchasePageBody() }).then(function () { toast("购买页已更新"); openPurchasePageDetail(id); }).catch(function (err) { toast(err.message); });
}

function renderPackages() {
  var current = state.appScope;
  return loadPackagesByApp(current).then(function (rows) {
    var filterBar = '<div class="toolbar">' +
      '<button type="button" onclick="openPackageCreate()">创建套餐</button>' +
      '<button class="secondary" type="button" onclick="exportPackages()">导出</button>' +
      "</div>";

    $("packages").innerHTML = panel("筛选与操作", filterBar) + '<div style="height:12px"></div>' +
      panel("套餐列表", table([
        { title: "ID", key: "id" },
        { title: "APP", key: "appId" },
        { title: "名称", key: "packageName" },
        { title: "类型", key: "packageType" },
        { title: "价格(元)", render: function (r) { return formatMoney(r.priceCents); } },
        { title: "天数", key: "durationDays" },
        { title: "状态", render: function (r) { return badge(r.status); } },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openPackageEdit(' + r.id + ')">编辑</button>' +
              '<button class="small" onclick="togglePackage(' + r.id + ', \'' + r.status + '\')">启停</button>' +
              '</div>';
          }
        }
      ], rows));
  });
}

function loadPackagesByApp(appId) {
  return api("/admin/api/packages" + queryString({ appId: appId })).then(function (rows) {
    return rows || [];
  });
}

function openPackageCreate() {
  loadApps().then(function (apps) {
    if (!apps.length) throw new Error("请先创建 APP");
    openModal("创建套餐", '<div class="form-grid">' +
      select("createPkgAppId", "APP", apps.map(function (a) {
        return { value: a.appId, label: a.appId + " / " + a.appName };
      }), queryFilters("packages").appId || apps[0].appId) +
      input("createPkgName", "套餐名", "月度会员") +
      select("createPkgType", "类型", [
        optionOf("MEMBERSHIP"),
        optionOf("FEATURE")
      ], "MEMBERSHIP") +
      input("createPkgPrice", "价格(元)", "9.90", { required: true, type: "number", hint: "单位：元" }) +
      input("createPkgDays", "天数", "30") +
      textarea("createPkgBenefits", "权益说明", "VIP 权益") +
      "</div>",
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="savePackageCreate()">创建</button>');
  }).catch(function (err) { toast(err.message); });
}

function savePackageCreate() {
  api("/admin/api/packages", {
    method: "POST",
    body: {
      appId: $("createPkgAppId").value,
      packageName: $("createPkgName").value,
      packageType: $("createPkgType").value,
      priceCents: centsFromYuanInput($("createPkgPrice").value) || 0,
      durationDays: Number($("createPkgDays").value),
      benefitsText: $("createPkgBenefits").value
    }
  }).then(function () {
    toast("套餐已创建");
    closeModal();
    renderPackages();
  }).catch(function (err) { toast(err.message); });
}

function openPackageEdit(id) {
  api("/admin/api/packages?appId=" + encodeURIComponent(queryFilters("packages").appId || "")).then(function (rows) {
    var item = findById(rows, id);
    if (!item) throw new Error("套餐不存在");
    openModal("编辑套餐", '<div class="form-grid">' +
      input("editPkgName", "套餐名", item.packageName) +
      input("editPkgPrice", "价格(元)", yuanInputFromCents(item.priceCents), { required: true, type: "number", hint: "单位：元" }) +
      input("editPkgDays", "天数", item.durationDays) +
      textarea("editPkgBenefits", "权益说明", item.benefitsText) +
      "</div>",
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="savePackageEdit(' + id + ')">保存</button>');
  }).catch(function (err) { toast(err.message); });
}

function savePackageEdit(id) {
  api("/admin/api/packages/" + id, {
    method: "PUT",
    body: {
      packageName: $("editPkgName").value,
      priceCents: centsFromYuanInput($("editPkgPrice").value) || 0,
      durationDays: Number($("editPkgDays").value),
      benefitsText: $("editPkgBenefits").value
    }
  }).then(function () {
    toast("套餐已更新");
    closeModal();
    renderPackages();
  }).catch(function (err) { toast(err.message); });
}

function togglePackage(id, status) {
  api("/admin/api/packages/" + id + "/status", {
    method: "PATCH",
    body: { status: status === "ENABLED" ? "DISABLED" : "ENABLED" }
  }).then(function () {
    toast("状态已更新");
    renderPackages();
  }).catch(function (err) { toast(err.message); });
}

function renderUsers(page) {
  if (typeof page === "number") setPage("users", page);
  page = currentPage("users");
  var filters = queryFilters("users");
  var sortBy = filters.sortBy || "id";
  var sortDirection = filters.sortDirection || "desc";
  var qs = ["page=" + page, "size=20"];
  if (filters.appId) qs.push("appId=" + encodeURIComponent(filters.appId));
  if (filters.keyword) qs.push("keyword=" + encodeURIComponent(filters.keyword));
  qs.push("sortBy=" + encodeURIComponent(sortBy));
  qs.push("sortDirection=" + encodeURIComponent(sortDirection));
  return api("/admin/api/users?" + qs.join("&")).then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<form class="toolbar user-search-bar" onsubmit="event.preventDefault(); applyUserFilter()">' +
      '<input id="userKeywordFilter" type="search" aria-label="搜索手机号、用户名或昵称" value="' + escapeAttr(filters.keyword || "") + '" placeholder="手机号、用户名或昵称">' +
      '<button class="secondary" type="submit">搜索</button>' +
      '<button class="secondary" type="button" onclick="exportUsers()">导出</button>' +
      "</form>";
    var sortBar = '<div class="user-list-sort">' +
      '<select id="userSortBy" aria-label="排序字段" onchange="applyUserSort()">' +
      [{ value: "id", label: "用户 ID" }, { value: "createdAt", label: "创建时间" },
        { value: "lastLoginAt", label: "最近登录" }, { value: "mobile", label: "手机号" },
        { value: "username", label: "用户名" }, { value: "nickname", label: "昵称" }].map(function (option) {
        return '<option value="' + option.value + '"' + (sortBy === option.value ? ' selected' : '') + '>' + option.label + '</option>';
      }).join("") + '</select>' +
      '<button class="secondary small" type="button" title="切换正序或倒序" aria-label="当前' + (sortDirection === "asc" ? "正序" : "倒序") + '，点击切换" onclick="toggleUserSortDirection()">' +
      (sortDirection === "asc" ? "正序 ↑" : "倒序 ↓") + '</button></div>';
    $("users").innerHTML =
      filterBar +
      '<div class="panel user-list-panel"><div class="panel-title user-list-heading"><span>用户列表</span>' + sortBar + '</div>' + table([
        { title: "ID", key: "id" },
        { title: "手机号", key: "mobile" },
        { title: "用户名", render: function (r) { return r.username || "-"; } },
        { title: "昵称", render: function (r) { return r.nickname || "-"; } },
        { title: "头像", render: function (r) { return r.avatarUrl ? '<a href="' + escapeHtml(r.avatarUrl) + '" target="_blank">查看</a>' : "-"; } },
        { title: "类型", key: "userType" },
        { title: "最近登录", render: function (r) { return r.lastLoginAt || "-"; } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openUserDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="openUserPasswordReset(' + r.id + ')">重置密码</button>' +
              '<button class="small" onclick="toggleUser(' + r.id + ', \'' + r.status + '\')">启停</button>' +
              '</div>';
          }
        }
      ], rows) + '</div>' +
      renderPager("users", pageMeta(data), "renderUsers");
  });
}

function applyUserFilter() {
  var filters = queryFilters("users");
  setFilters("users", { keyword: $("userKeywordFilter").value.trim(), sortBy: filters.sortBy || "id",
    sortDirection: filters.sortDirection || "desc" });
  renderUsers(0);
}

function applyUserSort() {
  var filters = queryFilters("users");
  setFilters("users", { keyword: $("userKeywordFilter").value.trim(), sortBy: $("userSortBy").value,
    sortDirection: filters.sortDirection || "desc" });
  renderUsers(0);
}

function toggleUserSortDirection() {
  var filters = queryFilters("users");
  setFilters("users", { keyword: $("userKeywordFilter").value.trim(), sortBy: $("userSortBy").value,
    sortDirection: filters.sortDirection === "asc" ? "desc" : "asc" });
  renderUsers(0);
}

function openUserDetail(id) {
  Promise.all([api("/admin/api/users/" + id + "/profile"), api("/admin/api/ai-points/users/" + id)]).then(function (result) {
    var profile = result[0];
    var points = result[1] || {};
    var user = profile.user || {};
    var stats = profile.stats || {};
    state.userEditContext = { id: id, user: user };
    openModal("用户详情",
      '<div class="user-profile-detail">' + sectionBlock("账户信息", userEditableFields(user, points) + userAccountFacts(user)) +
      sectionBlock("画像统计", userProfileStats(id, stats)) +
      sectionBlock("绑定 APP", compactTable([
        { title: "APP", key: "appId" },
        { title: "绑定类型", key: "bindType" },
        { title: "状态", render: function (r) { return badge(r.status); } },
        { title: "绑定时间", key: "bindAt" }
      ], profile.bindings || [])) + '</div>',
      '<button class="secondary" type="button" onclick="openUserLogs(' + user.id + ', \'' + (user.mobile || "") + '\')">查看登录日志</button>' +
      '<button class="secondary" type="button" onclick="openUserPasswordReset(' + user.id + ')">重置密码</button>' +
      '<button class="secondary" type="button" onclick="toggleUser(' + user.id + ', \'' + user.status + '\')">' + (user.status === "ENABLED" ? "停用账户" : "启用账户") + '</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>', "user-profile");
  }).catch(function (err) { toast(err.message); });
}

function userEditableFields(user, points) {
  return '<div class="detail-list user-editable-fields">' +
    userEditableField(user.id, "手机号", "mobile", user.mobile) +
    userEditableField(user.id, "用户名", "username", user.username) +
    userEditableField(user.id, "昵称", "nickname", user.nickname) +
    '<button class="detail-item detail-edit-value user-point-card" type="button" aria-label="查看 AI 点数，当前余额 ' + escapeAttr(formatPointValue(points.balancePoints)) + ' 点" onclick="openUserPointAdjust(' + user.id + ')"><span class="k">AI 点数</span><span class="v">' + formatPointValue(points.balancePoints) + ' 点</span></button>' +
    '</div>';
}

function userAccountFacts(user) {
  return '<div class="user-account-facts">' +
    '<span><b>ID</b>' + formatValue(user.id) + '</span>' +
    '<span><b>状态</b>' + formatValue(user.status) + '</span>' +
    '<span><b>类型</b>' + formatValue(user.userType) + '</span>' +
    '<span><b>最近登录</b>' + formatValue(user.lastLoginAt) + '</span>' +
    '<span><b>创建时间</b>' + formatValue(user.createdAt) + '</span></div>' +
    '<details class="user-account-more"><summary>更多账户信息</summary><div class="user-account-facts">' +
    '<span><b>密码设置时间</b>' + formatValue(user.passwordSetAt) + '</span>' +
    '<span><b>需改密</b>' + (user.mustChangePassword ? "是" : "否") + '</span>' +
    '<span><b>更新时间</b>' + formatValue(user.updatedAt) + '</span>' +
    (user.avatarUrl ? '<span><b>头像</b><a href="' + escapeAttr(user.avatarUrl) + '" target="_blank" rel="noopener">查看</a></span>' : '') +
    '</div></details>';
}

function userProfileStats(userId, stats) {
  var items = [
    ["绑定 APP", "bindings", stats.bindingCount], ["设备", "devices", stats.deviceCount],
    ["登录", "logins", stats.loginCount], ["启动", "launches", stats.launchCount],
    ["订单", "orders", stats.orderCount], ["支付订单", "paidOrders", stats.paidOrderCount],
    ["会员", "members", stats.memberCount], ["文件", "files", stats.fileCount],
    ["占用空间", "files", formatBytes(stats.usedBytes || 0)]
  ];
  return '<div class="metric-grid compact user-profile-stats">' + items.map(function (item) {
    return '<button class="metric profile-stat-button" type="button" onclick="openUserProfileRecords(' + userId + ',&#39;' + item[1] + '&#39;)"><span class="label">' +
      escapeHtml(item[0]) + '</span><span class="value">' + formatValue(item[2] || 0) + '</span></button>';
  }).join("") + '</div>';
}

function openUserProfileRecords(userId, kind, page) {
  var labels = { bindings: "绑定 APP", devices: "设备记录", logins: "登录记录", launches: "启动记录", orders: "订单记录", paidOrders: "支付订单", members: "会员记录", files: "文件记录" };
  var columns = {
    bindings: [{ title: "APP", key: "appId" }, { title: "绑定类型", key: "bindType" }, { title: "状态", key: "status" }, { title: "绑定时间", key: "bindAt" }],
    devices: [{ title: "APP", key: "appId" }, { title: "设备码", key: "deviceCode" }, { title: "状态", key: "bindStatus" }, { title: "最近启动", key: "lastLaunchAt" }],
    logins: [{ title: "时间", key: "createdAt" }, { title: "APP", key: "appId" }, { title: "手机号", key: "mobile" }, { title: "类型", key: "loginType" }, { title: "结果", key: "resultStatus" }],
    launches: [{ title: "时间", key: "createdAt" }, { title: "APP", key: "appId" }, { title: "设备", key: "deviceId" }, { title: "事件", key: "eventType" }, { title: "版本", key: "version" }],
    orders: [{ title: "APP", key: "appId" }, { title: "订单号", key: "orderNo" }, { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } }, { title: "状态", key: "payStatus" }],
    paidOrders: [{ title: "APP", key: "appId" }, { title: "订单号", key: "orderNo" }, { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } }, { title: "状态", key: "payStatus" }],
    members: [{ title: "APP", key: "appId" }, { title: "主体", key: "memberSubjectType" }, { title: "状态", key: "status" }, { title: "到期", key: "expireAt" }],
    files: [{ title: "APP", key: "appId" }, { title: "路径", key: "virtualPath" }, { title: "大小", render: function (r) { return formatBytes(r.sizeBytes); } }, { title: "类型", key: "fileCategory" }]
  };
  if (!labels[kind]) return;
  page = page || 0;
  var context = state.userProfileRecords;
  if (!context || context.userId !== userId || context.kind !== kind) {
    context = { userId: userId, kind: kind };
    state.userProfileRecords = context;
    state.userPointHistory = null;
    openSubModal(labels[kind], '<div id="userProfileRecordsList">加载中...</div>',
      '<button class="secondary" type="button" onclick="closeSubModal()">关闭</button>');
  }
  var request = context.request = (context.request || 0) + 1;
  var list = $("userProfileRecordsList");
  if (list) list.textContent = "加载中...";
  api("/admin/api/users/" + userId + "/profile/records?kind=" + encodeURIComponent(kind) + "&page=" + page + "&size=50").then(function (data) {
    if (state.userProfileRecords !== context || context.request !== request) return;
    var list = $("userProfileRecordsList");
    if (!list) return;
    var pageButtons = '<div class="pager"><span class="meta">共 ' + data.totalElements + ' 条，第 ' + (data.number + 1) + ' / ' + Math.max(data.totalPages, 1) + ' 页</span>' +
      '<button class="small" type="button" ' + (data.first ? 'disabled' : '') + ' onclick="openUserProfileRecords(' + userId + ',&#39;' + kind + '&#39;,' + (page - 1) + ')">上一页</button>' +
      '<button class="small" type="button" ' + (data.last ? 'disabled' : '') + ' onclick="openUserProfileRecords(' + userId + ',&#39;' + kind + '&#39;,' + (page + 1) + ')">下一页</button></div>';
    list.innerHTML = table(columns[kind], data.content || []) + pageButtons;
  }).catch(function (err) {
    if (state.userProfileRecords !== context || context.request !== request) return;
    var list = $("userProfileRecordsList");
    if (list) list.innerHTML = '<div class="muted">记录加载失败</div><button class="secondary small" type="button" onclick="openUserProfileRecords(' + userId + ',&#39;' + kind + '&#39;,' + page + ')">重试</button>';
    toast(err.message);
  });
}

function userEditableField(userId, label, field, value) {
  return '<button class="detail-item detail-edit-value" type="button" onclick="openUserInlineEdit(' +
    Number(userId) + ',&#39;' + field + '&#39;)"><span class="k">' + label + '</span><span class="v">' +
    (value ? escapeHtml(value) : '<span class="muted">未设置</span>') +
    '</span></button>';
}

function openUserInlineEdit(userId, field) {
  var context = state.userEditContext;
  if (!context || context.id !== userId || ["mobile", "username", "nickname"].indexOf(field) < 0) return;
  var labels = { mobile: "手机号", username: "用户名", nickname: "昵称" };
  var user = context.user;
  openSubModal("编辑" + labels[field], '<div class="form-grid">' + input("inlineUserValue", labels[field], user[field] || "", { required: field !== "nickname" }) + '</div>',
    '<button class="secondary" type="button" onclick="closeSubModal()">取消</button><button type="button" onclick="saveUserInlineEdit(' + userId + ',&#39;' + field + '&#39;)">保存</button>');
}

function saveUserInlineEdit(userId, field) {
  var context = state.userEditContext;
  if (!context || context.id !== userId) return;
  var updated = Object.assign({}, context.user);
  updated[field] = $("inlineUserValue").value;
  api("/admin/api/users/" + userId + "/profile", { method: "PUT", body: {
    mobile: updated.mobile,
    username: updated.username,
    nickname: updated.nickname
  }}).then(function () {
    toast("资料已更新");
    closeSubModal();
    renderUsers(currentPage("users"));
    openUserDetail(userId);
  }).catch(function (err) { toast(err.message); });
}

function openUserPointAdjust(userId) {
  state.userProfileRecords = null;
  state.userPointHistory = { userId: userId, page: 0 };
  openSubModal("AI 点数", '<div class="user-point-detail">' +
    '<form class="form-grid point-adjust-form" onsubmit="event.preventDefault(); saveUserPointAdjust(' + userId + ')">' +
    select("pointAdjustDirection", "操作", [{ value: "1", label: "增加" }, { value: "-1", label: "扣减" }], "1") +
    input("pointAdjustAmount", "点数", "100", { type: "number", step: "0.000001", required: true }) +
    input("pointAdjustReason", "原因", "管理员调整", { required: true }) +
    '<input id="pointAdjustRequestKey" type="hidden" value="' + escapeAttr(newUserPointRequestKey(userId)) + '">' +
    '<div class="form-actions"><button id="pointAdjustSubmit" type="submit">确认调整</button></div></form>' +
    '<div id="pointBalanceSummary" class="point-balance-summary"></div>' +
    sectionBlock("点数流水", '<div id="pointTransactionList">加载中...</div>') + '</div>',
    '<button class="secondary" type="button" onclick="closeSubModal()">关闭</button>');
  refreshUserPointSummary(userId);
  loadUserPointTransactions(userId, 0);
}

function newUserPointRequestKey(userId) {
  return "admin-" + userId + "-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2);
}

function formatPointValue(value) {
  if (value === null || value === undefined) return "0";
  return String(value).replace(/(\.\d*?)0+$/, "$1").replace(/\.$/, "");
}

function refreshUserPointSummary(userId) {
  var context = state.userPointHistory;
  if (!context || context.userId !== userId) return Promise.resolve();
  var request = context.summaryRequest = (context.summaryRequest || 0) + 1;
  return api("/admin/api/ai-points/users/" + userId).then(function (points) {
    if (state.userPointHistory !== context || context.summaryRequest !== request) return;
    var summary = $("pointBalanceSummary");
    if (summary) summary.textContent = "当前余额 " + formatPointValue(points.balancePoints) + " 点 · 累计发放 " + formatPointValue(points.totalGrantedPoints) + " · 累计消费 " + formatPointValue(points.totalSpentPoints);
    var pointButton = document.querySelector(".user-profile-detail .user-point-card");
    if (pointButton) {
      pointButton.querySelector(".v").textContent = formatPointValue(points.balancePoints) + " 点";
      pointButton.setAttribute("aria-label", "查看 AI 点数，当前余额 " + formatPointValue(points.balancePoints) + " 点");
    }
  }).catch(function (err) { if (state.userPointHistory === context) toast(err.message); });
}

function loadUserPointTransactions(userId, page) {
  var context = state.userPointHistory;
  if (!context || context.userId !== userId || page < 0) return;
  context.page = page;
  var request = context.request = (context.request || 0) + 1;
  api("/admin/api/ai-points/users/" + userId + "/transactions?page=" + page + "&size=20").then(function (data) {
    if (state.userPointHistory !== context || context.request !== request) return;
    var list = $("pointTransactionList");
    if (!list) return;
    var rows = data.content || [];
    var columns = [
      { title: "时间", key: "createdAt" },
      { title: "来源 APP", key: "appId" },
      { title: "类型", render: function (r) { return r.deltaPoints > 0 ? "增加" : "扣减"; } },
      { title: "事项", render: function (r) {
        var feature = labelOf(r.featureName);
        return formatValue(r.featureName === "ADMIN_ADJUST" ? r.model : (r.model ? feature + " · " + r.model : feature));
      } },
      { title: "变动", render: function (r) { return (r.deltaPoints > 0 ? "+" : "") + formatPointValue(r.deltaPoints); } },
      { title: "变动后", render: function (r) { return formatPointValue(r.balanceAfter); } }
    ];
    list.innerHTML = table(columns, rows) + '<div class="pager"><span class="meta">共 ' + data.totalElements + ' 条，第 ' + (data.number + 1) + ' / ' + Math.max(1, data.totalPages) + ' 页</span>' +
      '<button class="secondary small" type="button"' + (data.first ? ' disabled' : '') + ' onclick="loadUserPointTransactions(' + userId + ',' + (page - 1) + ')">上一页</button>' +
      '<button class="secondary small" type="button"' + (data.last ? ' disabled' : '') + ' onclick="loadUserPointTransactions(' + userId + ',' + (page + 1) + ')">下一页</button></div>';
  }).catch(function (err) {
    if (state.userPointHistory !== context || context.request !== request) return;
    var list = $("pointTransactionList");
    if (list) list.innerHTML = '<div class="muted">流水加载失败</div><button class="secondary small" type="button" onclick="loadUserPointTransactions(' + userId + ',' + page + ')">重试</button>';
    toast(err.message);
  });
}

function saveUserPointAdjust(userId) {
  var amount = $("pointAdjustAmount").value.trim();
  if (!/^(?:0|[1-9]\d{0,17})(?:\.\d{1,6})?$/.test(amount) || Number(amount) <= 0) {
    toast("点数必须大于 0，最多保留 6 位小数"); return;
  }
  var delta = $("pointAdjustDirection").value === "-1" ? "-" + amount : amount;
  var reason = $("pointAdjustReason").value.trim();
  if (!reason) { toast("请填写调整原因"); return; }
  var submit = $("pointAdjustSubmit");
  submit.disabled = true;
  api("/admin/api/ai-points/adjust", { method: "POST", body: {
    userId: userId,
    deltaPoints: delta,
    reason: reason,
    requestKey: $("pointAdjustRequestKey").value
  }}).then(function (result) {
    toast("点数已调整，当前余额 " + formatPointValue(result.balancePoints));
    var key = $("pointAdjustRequestKey");
    if (!key) return;
    key.value = newUserPointRequestKey(userId);
    refreshUserPointSummary(userId);
    loadUserPointTransactions(userId, 0);
  }).catch(function (err) { toast(err.message); }).finally(function () { submit.disabled = false; });
}

function openUserLogs(userId, mobile) {
  setPage("logs", 0);
  state.logTab = "app-logins";
  setFilters("logs", { keyword: String(userId || mobile || "") });
  closeModal();
  switchView("logs");
}

function openUserPasswordReset(id) {
  openModal("重置用户密码", '<div class="form-grid">' +
    input("resetUserPassword", "新密码", "", { type: "password" }) +
    "</div>",
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button class="danger" type="button" onclick="resetUserPassword(' + id + ')">确认重置</button>');
}

function resetUserPassword(id) {
    api("/admin/api/users/" + id + "/reset-password", {
      method: "POST",
      body: { password: $("resetUserPassword").value }
    }).then(function () {
      toast("密码已重置");
      closeModal();
      renderUsers(currentPage("users"));
    }).catch(function (err) { toast(err.message); });
}

function toggleUser(id, status) {
  api("/admin/api/users/" + id + "/status", {
    method: "PATCH",
    body: { status: status === "ENABLED" ? "DISABLED" : "ENABLED" }
  }).then(function () {
    toast("用户状态已更新");
    renderUsers(currentPage("users"));
    openUserDetail(id);
  }).catch(function (err) { toast(err.message); });
}

function renderBindings(page) {
  if (typeof page === "number") setPage("bindings", page);
  page = currentPage("bindings");
  var filters = queryFilters("bindings");
  setFilters("bindings", {
        userId: filters.userId || "",
    status: filters.status || ""
  });
  var qs = ["page=" + page, "size=20"];
  if (filters.appId) qs.push("appId=" + encodeURIComponent(filters.appId));
  if (filters.userId) qs.push("userId=" + encodeURIComponent(filters.userId));
  if (filters.status) qs.push("status=" + encodeURIComponent(filters.status));
  return api("/admin/api/user-bindings?" + qs.join("&")).then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<div class="toolbar">' +
      input("bindingUserFilter", "用户 ID", filters.userId || "") +
      select("bindingStatusFilter", "状态", [
        { value: "", label: "全部状态" },
        optionOf("ENABLED"),
        optionOf("DISABLED")
      ], filters.status || "") +
      '<button class="secondary" type="button" onclick="applyBindingFilter()">筛选</button>' +
      '</div>';
    $("bindings").innerHTML =
      panel("", filterBar) +
      '<div style="height:12px"></div>' +
      panelTitleActions("绑定列表",
        '<button type="button" onclick="openBindingCreate()">新建绑定</button>' +
        '<button class="secondary" type="button" onclick="exportBindings()">导出</button>') +
      table([
        { title: "ID", key: "id" },
        { title: "用户 ID", key: "userId" },
        { title: "APP", key: "appId" },
        { title: "类型", key: "bindType" },
        { title: "状态", render: function (r) { return badge(r.status); } },
        { title: "绑定时间", key: "bindAt" },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openBindingDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="toggleBinding(' + r.id + ', \'' + r.status + '\')">启停</button>' +
              '</div>';
          }
        }
      ], rows) +
      renderPager("bindings", pageMeta(data), "renderBindings") +
      '</div>';
  });
}

function applyBindingFilter() {
  setFilters("bindings", {
    userId: $("bindingUserFilter").value,
    status: $("bindingStatusFilter").value
  });
  renderBindings(0);
}

function openBindingCreate() {
  loadApps().then(function (apps) {
    if (!apps.length) throw new Error("请先创建 APP");
    var filters = queryFilters("bindings");
    var appOptions = apps.map(function (a) {
      return { value: a.appId, label: a.appId + " / " + a.appName };
    });
    openModal("新建绑定", '<div class="form-grid">' +
      select("bindingCreateAppId", "APP", appOptions, filters.appId || apps[0].appId) +
      input("bindingCreateUserId", "用户 ID") +
      select("bindingCreateType", "绑定类型", [
        optionOf("MOBILE_LOGIN"),
        optionOf("DEVICE_BIND")
      ], "MOBILE_LOGIN") +
      '</div>',
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="createBinding()">创建</button>');
  }).catch(function (err) { toast(err.message); });
}

function createBinding() {
  api("/admin/api/user-bindings", {
    method: "POST",
    body: {
      appId: $("bindingCreateAppId").value,
      userId: $("bindingCreateUserId").value ? Number($("bindingCreateUserId").value) : null,
      bindType: $("bindingCreateType").value
    }
  }).then(function () {
    toast("绑定已创建");
    closeModal();
    renderBindings(0);
  }).catch(function (err) { toast(err.message); });
}

function openBindingDetail(id) {
  api("/admin/api/user-bindings/" + id).then(function (item) {
    openModal("绑定详情", detailList({
      "ID": item.id,
      "用户 ID": item.userId,
      "APP": item.appId,
      "绑定类型": item.bindType,
      "状态": item.status,
      "绑定时间": item.bindAt,
      "创建时间": item.createdAt,
      "更新时间": item.updatedAt
    }), '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function toggleBinding(id, status) {
  api("/admin/api/user-bindings/" + id + "/status", {
    method: "PATCH",
    body: { status: status === "ENABLED" ? "DISABLED" : "ENABLED" }
  }).then(function () {
    toast("绑定状态已更新");
    renderBindings(currentPage("bindings"));
  }).catch(function (err) { toast(err.message); });
}

function renderDevices(page) {
  if (typeof page === "number") setPage("devices", page);
  page = currentPage("devices");
  var filters = queryFilters("devices");
  return api("/admin/api/devices" + queryString({ appId: filters.appId, keyword: filters.keyword, page: page, size: 20 })).then(function (data) {
    var rows = pageContent(data);
    state.deviceRows = rows;
    var filterBar = '<form class="toolbar" onsubmit="event.preventDefault(); applyDeviceFilter()">' +
      input("deviceKeyword", "用户 ID、设备 ID 或设备码", filters.keyword || "", {required: false, type: "search"}) +
      '<button class="secondary" type="submit">搜索</button>' +
      '<button class="secondary" type="button" onclick="exportDevices()">导出</button></form>';
    $("devices").innerHTML = panel("", filterBar) + '<div style="height:12px"></div>' +
      panel("设备列表", table([
        { title: "ID", key: "id" },
        { title: "APP", key: "appId" },
        { title: "设备码", key: "deviceCode" },
        { title: "设备名", key: "deviceName" },
        { title: "类型", key: "deviceType" },
        { title: "用户 ID", key: "userId" },
        { title: "绑定状态", render: function (r) { return badge(r.bindStatus); } },
        { title: "最近启动", key: "lastLaunchAt" },
        {
          title: "操作",
          render: function (r) {
          return '<div class="actions">' +
              '<button class="small" onclick="openDeviceDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="openDeviceCodeEdit(' + r.id + ')">改设备码</button>' +
              '<button class="small" onclick="openDeviceBindUser(' + r.id + ')">绑定用户</button>' +
              '<button class="small danger" onclick="unbindDevice(' + r.id + ')">解绑</button>' +
              '<button class="small ' + (r.bindStatus === "BLACKLISTED" ? "" : "danger") + '" onclick="toggleDeviceBlacklist(' + r.id + ', \'' + r.bindStatus + '\')">' + (r.bindStatus === "BLACKLISTED" ? "解除拉黑" : "拉黑") + '</button>' +
              '</div>';
          }
        }
      ], rows)) +
      renderPager("devices", pageMeta(data), "renderDevices");
  });
}

function applyDeviceFilter() {
  setFilters("devices", { keyword: $("deviceKeyword").value.trim() });
  renderDevices(0);
}

function openDeviceDetail(id) {
  api("/admin/api/devices/" + id + "/aggregate").then(function (data) {
    var item = data.device;
    var body = detailList({
      "ID": item.id,
      "APP": item.appId,
      "设备码": item.deviceCode,
      "设备名": item.deviceName,
      "设备类型": item.deviceType,
      "设备指纹": item.deviceFingerprint,
      "用户 ID": item.userId,
      "绑定状态": item.bindStatus,
      "绑定时间": item.bindAt,
      "最近启动": item.lastLaunchAt,
      "会员状态": data.deviceMember ? data.deviceMember.status : "无",
      "会员到期": data.deviceMember ? data.deviceMember.expireAt : "-",
      "总使用时长": data.usageStats ? formatDuration(data.usageStats.totalDurationSeconds) : "-",
      "平均使用时长": data.usageStats ? formatDuration(data.usageStats.averageDurationSeconds) : "-"
    }) + sectionBlock("关键指标", statsGrid(data.stats)) +
      sectionBlock("最近订单", compactTable([
        { title: "ID", key: "id" }, { title: "订单号", key: "orderNo" }, { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } }, { title: "状态", render: function (r) { return badge(r.payStatus); } }
      ], data.recentOrders)) +
      sectionBlock("最近启动", compactTable([
        { title: "ID", key: "id" }, { title: "平台", key: "platform" }, { title: "版本", key: "version" }, { title: "时长", render: function (r) { return formatDuration(r.durationSeconds); } }, { title: "时间", render: function (r) { return formatDateTime(r.createdAt); } }
      ], data.recentLaunches)) +
      sectionBlock("设备码修改历史", compactTable([
        { title: "时间", key: "createdAt" }, { title: "旧设备码", key: "oldDeviceCode" }, { title: "新设备码", key: "newDeviceCode" }, { title: "原因", key: "reason" }, { title: "管理员", key: "adminUsername" }
      ], data.recentDeviceCodeChanges));
    openModal("设备详情", body,
      '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(item.deviceCode || "") + '\')">复制设备码</button>' +
      '<button class="' + (item.bindStatus === "BLACKLISTED" ? "secondary" : "danger") + '" type="button" onclick="toggleDeviceBlacklist(' + item.id + ', \'' + item.bindStatus + '\')">' + (item.bindStatus === "BLACKLISTED" ? "解除拉黑" : "拉黑") + '</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function openDeviceCodeEdit(id) {
  var rows = state.deviceRows || [];
  var item = findById(rows, id);
  if (!item) {
    toast("设备不存在");
    return;
  }
  openModal("修改设备码", '<div class="form-grid">' +
    input("editDeviceCode", "设备码", item.deviceCode) +
    '<div class="field-hint">会员权益绑定在 Device ID 上，修改设备码用于管理员处理用户换设备。</div>' +
    '</div>',
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button type="button" onclick="saveDeviceCodeEdit(' + id + ')">保存</button>');
}

function saveDeviceCodeEdit(id) {
  var nextCode = $("editDeviceCode").value;
  openRiskConfirm("确认修改设备码", "会员权益绑定在 Device ID 上。修改设备码会把该会员资格迁移给新的设备码使用。", "确认修改", function (reason) {
    api("/admin/api/devices/" + id + "/device-code", {
      method: "PATCH",
      body: { deviceCode: nextCode, reason: reason, confirmReason: reason }
    }).then(function () {
      toast("设备码已更新");
      closeModal();
      renderDevices(currentPage("devices"));
    }).catch(function (err) { toast(err.message); });
  });
}

function openDeviceBindUser(id) {
  openModal("绑定设备用户", '<div class="form-grid">' +
    input("bindDeviceUserId", "用户 ID") +
    '</div>',
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button type="button" onclick="saveDeviceBindUser(' + id + ')">绑定</button>');
}

function saveDeviceBindUser(id) {
  api("/admin/api/devices/" + id + "/bind-user", {
    method: "POST",
    body: { userId: $("bindDeviceUserId").value ? Number($("bindDeviceUserId").value) : null }
  }).then(function () {
    toast("设备已绑定用户");
    closeModal();
    renderDevices(currentPage("devices"));
  }).catch(function (err) { toast(err.message); });
}

function unbindDevice(id) {
  openRiskConfirm("确认解绑设备", "解绑会移除设备与用户的绑定关系，但不会删除设备记录。", "确认解绑", function (reason) {
    api("/admin/api/devices/" + id + "/unbind", { method: "POST", body: { confirmReason: reason } }).then(function () {
      toast("设备已解绑");
      closeModal();
      renderDevices(currentPage("devices"));
    }).catch(function (err) { toast(err.message); });
  });
}

function renderMembers(page) {
  if (typeof page === "number") setPage("members", page);
  page = currentPage("members");
  var filters = queryFilters("members");
  var currentApp = filters.appId || "";
  return api("/admin/api/members?appId=" + encodeURIComponent(currentApp) + "&page=" + page + "&size=20").then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<div class="toolbar">' +
      '<button type="button" onclick="openGrantMember()">赠送会员</button>' +
      '<button class="secondary" type="button" title="配置全局点数权益" onclick="openPointBenefitDefaults(false)">会员配置</button>' +
      '<button class="secondary" type="button" onclick="exportMembers()">导出</button>' +
      "</div>";
    $("members").innerHTML = panel("会员列表", filterBar + table([
        { title: "ID", key: "id" },
        { title: "APP", key: "appId" },
        { title: "主体", key: "memberSubjectType" },
        { title: "用户", key: "userId" },
        { title: "设备", key: "deviceId" },
        { title: "到期", render: function (r) { return r.permanent ? "永久" : formatValue(r.expireAt); } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openMemberDetail(' + r.id + ')">详情</button>' +
              '<button class="small danger" onclick="cancelMember(' + r.id + ')">取消</button>' +
              '</div>';
          }
        }
      ], rows)) +
      renderPager("members", pageMeta(data), "renderMembers");
  });
}

function openPointBenefitDefaults(useSubModal) {
  api("/admin/api/ai-points/benefit-defaults").then(function (benefits) {
    var show = useSubModal ? openSubModal : openModal;
    var close = useSubModal ? closeSubModal : closeModal;
    show("全局点数权益",
      '<form id="sharedPointBenefitsForm"><div class="form-grid">' +
      pointBenefitFields("sharedBenefit", benefits, true) + '</div></form>',
      '<button id="cancelSharedPointBenefits" class="secondary" type="button">取消</button>' +
      '<button id="saveSharedPointBenefits" type="submit" form="sharedPointBenefitsForm">保存</button>');
    $("cancelSharedPointBenefits").onclick = function () { close(); };
    $("sharedPointBenefitsForm").onsubmit = function (event) {
      event.preventDefault();
      var body;
      try { body = readPointBenefits("sharedBenefit", true); }
      catch (err) { toast(err.message); return; }
      var save = $("saveSharedPointBenefits");
      if (save.disabled) return;
      save.disabled = true;
      api("/admin/api/ai-points/benefit-defaults", { method: "PUT", body: body }).then(function () {
        if (save.isConnected) close();
        toast("点数权益已保存");
      }).catch(function (err) { toast(err.message); }).finally(function () { save.disabled = false; });
    };
  }).catch(function (err) { toast(err.message); });
}

function openGrantMember() {
  loadApps().then(function (apps) {
    if (!apps.length) throw new Error("请先创建 APP");
    openModal("赠送会员", '<div class="form-grid">' +
      select("grantAppId", "APP", apps.map(function (a) {
        return { value: a.appId, label: a.appId + " / " + a.appName };
      }), queryFilters("members").appId || apps[0].appId) +
      select("grantSubject", "主体", [
        optionOf("USER"),
        optionOf("DEVICE")
      ], "USER") +
      input("grantUserId", "用户 ID", "", { required: false, conditional: true, hint: "主体为 USER 时必填" }) +
      input("grantDeviceId", "设备 ID", "", { required: false, conditional: true, hint: "主体为 DEVICE 时必填" }) +
      input("grantPackageId", "套餐 ID") +
      input("grantDays", "天数", "30") +
      "</div>",
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="saveGrantMember()">赠送</button>');
  }).catch(function (err) { toast(err.message); });
}

function saveGrantMember() {
  api("/admin/api/members/grant", {
    method: "POST",
    body: {
      appId: $("grantAppId").value,
      subjectType: $("grantSubject").value,
      userId: $("grantUserId").value ? Number($("grantUserId").value) : null,
      deviceId: $("grantDeviceId").value ? Number($("grantDeviceId").value) : null,
      packageId: Number($("grantPackageId").value),
      durationDays: Number($("grantDays").value)
    }
  }).then(function () {
    toast("会员已赠送");
    closeModal();
    renderMembers(currentPage("members"));
  }).catch(function (err) { toast(err.message); });
}

function openMemberDetail(id) {
  api("/admin/api/members/" + id).then(function (item) {
    openModal("会员详情", detailList({
      "ID": item.id,
      "APP": item.appId,
      "主体": item.memberSubjectType,
      "用户": item.userId,
      "设备": item.deviceId,
      "套餐": item.packageId,
      "开始时间": item.startAt,
      "到期时间": item.permanent ? "永久有效" : item.expireAt,
      "状态": item.status,
      "订单 ID": item.orderId
    }) + '<div class="form-grid">' +
      input("memberEditType", "会员类型", item.membershipType) +
      input("memberEditLevel", "会员等级", item.membershipLevel, "number") +
      (item.permanent ? "" : input("memberEditExpiry", "到期时间", String(item.expireAt || "").slice(0, 16), "datetime-local")) +
      '</div>', '<button id="saveMemberDetail" type="button">保存</button>');
    $("saveMemberDetail").onclick = function () {
      var button = this;
      button.disabled = true;
      api("/admin/api/members/" + id, { method: "PATCH", body: {
        membershipType: $("memberEditType").value.trim(),
        membershipLevel: Number($("memberEditLevel").value),
        expireAt: item.permanent ? item.expireAt : $("memberEditExpiry").value
      }}).then(function () { closeModal(); renderMembers(currentPage("members")); })
        .catch(function (err) { toast(err.message); })
        .finally(function () { button.disabled = false; });
    };
  }).catch(function (err) { toast(err.message); });
}

function cancelMember(id) {
  openRiskConfirm("确认取消会员", "取消后会员会立即失效，请确认这是管理员手动处理。", "确认取消", function (reason) {
    api("/admin/api/members/" + id + "/cancel", { method: "POST", body: { confirmReason: reason } }).then(function () {
      toast("会员已取消");
      closeModal();
      renderMembers(currentPage("members"));
    }).catch(function (err) { toast(err.message); });
  });
}

function renderOrders(page) {
  if (typeof page === "number") setPage("orders", page);
  page = currentPage("orders");
  var filters = queryFilters("orders");
  var currentApp = filters.appId || "";
  setFilters("orders", { keyword: filters.keyword || "" });
  var orderQs = ["appId=" + encodeURIComponent(currentApp), "page=" + page, "size=20"];
  if (filters.keyword) orderQs.push("keyword=" + encodeURIComponent(filters.keyword));
  return api("/admin/api/orders?" + orderQs.join("&")).then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<div class="toolbar">' +
      input("orderKeywordFilter", "订单/设备/交易/手机号", filters.keyword || "", { required: false }) +
      '<button class="secondary" type="button" onclick="applyOrderFilter()">筛选</button>' +
      '<button type="button" onclick="openOrderCreate()">创建订单</button>' +
      '<button class="secondary" type="button" onclick="exportOrders()">导出</button>' +
      "</div>";
    $("orders").innerHTML = panel("", filterBar) + '<div style="height:12px"></div>' +
      panel("订单列表", table([
        { title: "ID", key: "id" },
        { title: "订单号", key: "orderNo" },
        { title: "APP", key: "appId" },
        { title: "用户", key: "userId" },
        { title: "设备", key: "deviceId" },
        { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } },
        { title: "退款(元)", render: function (r) { return formatMoney(r.refundedAmountCents); } },
        { title: "渠道", render: function (r) { return formatValue(r.payChannel); } },
        { title: "状态", render: function (r) {
          return r.payStatus === "PENDING" && r.manualPaymentReportedAt ? "已提交付款，待核对" : badge(r.payStatus);
        } },
        {
          title: "操作",
          render: function (r) {
            var actions = '<button class="small" onclick="openOrderDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="queryChannelOrder(' + r.id + ',' +
                (r.payChannel === "ALIPAY" && r.shopPlanId != null &&
                  (r.payStatus === "PENDING" || r.payStatus === "CANCELLED")) + ')">查单</button>';
            if (r.payStatus === "PENDING") {
              actions += '<button class="small" onclick="markPaid(' + r.id + ')">确认收款</button>' +
                '<button class="small danger" onclick="closeOrder(' + r.id + ')">关闭</button>';
            }
            return '<div class="actions">' +
              actions +
              '</div>';
          }
        }
      ], rows)) +
      renderPager("orders", pageMeta(data), "renderOrders");
  });
}

function applyOrderFilter() {
  setFilters("orders", { keyword: $("orderKeywordFilter").value });
  renderOrders(0);
}

function openOrderCreate() {
  loadApps().then(function (apps) {
    if (!apps.length) throw new Error("请先创建 APP");
    openModal("创建订单", '<div class="form-grid">' +
      select("createOrderAppId", "APP", apps.map(function (a) {
        return { value: a.appId, label: a.appId + " / " + a.appName };
      }), queryFilters("orders").appId || apps[0].appId) +
      input("createOrderUserId", "用户 ID", "", { required: false, conditional: true, hint: "账号会员订单时填写" }) +
      input("createOrderDeviceId", "设备 ID", "", { required: false, conditional: true, hint: "设备会员订单时填写" }) +
      input("createOrderPackageId", "套餐 ID") +
      select("createOrderChannel", "支付渠道", paymentChannelOptions(false), "ALIPAY") +
      select("createOrderPayMode", "拉起方式", [
        { value: "QR", label: "扫码支付/二维码" },
        { value: "PAGE", label: "浏览器网页支付" },
        { value: "APP", label: "App SDK 支付" }
      ], "QR") +
      input("createOrderReturnUrl", "同步跳转地址", paymentReturnTemplate(), { required: false }) +
      '</div>',
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="saveOrderCreate()">创建</button>');
  }).catch(function (err) { toast(err.message); });
}

function saveOrderCreate() {
  api("/api/payment/create-order", {
    method: "POST",
    body: {
      appId: $("createOrderAppId").value,
      userId: $("createOrderUserId").value ? Number($("createOrderUserId").value) : null,
      deviceId: $("createOrderDeviceId").value ? Number($("createOrderDeviceId").value) : null,
      packageId: Number($("createOrderPackageId").value),
      payChannel: $("createOrderChannel").value,
      payMode: $("createOrderPayMode").value,
      returnUrl: $("createOrderReturnUrl").value
    }
  }).then(function (data) {
    toast("订单已创建: " + data.orderNo);
    closeModal();
    openPaymentResult(data);
    renderOrders(0);
  }).catch(function (err) { toast(err.message); });
}

function openPaymentResult(data) {
  var params = data.paymentParams || {};
  var rawPay = params.qrCode || params.payUrl || params.browserUrl || params.orderString || "";
  var publicPayUrl = "/pay.html?orderNo=" + encodeURIComponent(data.orderNo) + "&payUrl=" + encodeURIComponent(rawPay);
  var body = detailList({
    "订单号": data.orderNo,
    "金额(元)": yuanText(data.amountCents),
    "渠道": params.provider,
    "拉起方式": params.payMode,
    "二维码/支付链接": params.qrCode || params.payUrl || params.browserUrl,
    "公开支付页": location.origin + publicPayUrl,
    "App orderString": params.orderString
  });
  var footer = '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(rawPay) + '\')">复制支付参数</button>';
  footer += '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(location.origin + publicPayUrl) + '\')">复制支付页 URL</button>';
  if (rawPay) footer += '<button type="button" onclick="window.open(\'' + escapeHtml(publicPayUrl) + '\', \'_blank\')">打开支付页</button>';
  footer += '<button class="secondary" type="button" onclick="closeModal()">关闭</button>';
  openModal("支付参数", body, footer);
}

function queryChannelOrder(id, canReconcile) {
  api("/admin/api/orders/" + id + "/channel-query").then(function (data) {
    var footer = '<button class="secondary" type="button" onclick="closeModal()">关闭</button>';
    if (canReconcile && data.success && ["TRADE_SUCCESS", "TRADE_FINISHED"].indexOf(data.status) !== -1) {
      footer += '<button type="button" onclick="reconcileShopOrder(' + id + ',this)">补发权益</button>';
    }
    openModal("渠道查单结果", detailList({
      "支持": data.supported,
      "成功": data.success,
      "交易号": data.tradeNo,
      "订单号": data.orderNo,
      "金额(元)": data.amountCents == null ? null : yuanText(data.amountCents),
      "状态": data.status,
      "消息": data.message,
      "原始响应": JSON.stringify(data.raw || {})
    }), footer);
  }).catch(function (err) { toast(err.message); });
}

function reconcileShopOrder(id, button) {
  button.disabled = true;
  api("/admin/api/orders/" + id + "/reconcile", { method: "POST" }).then(function (data) {
    toast(data.fulfilled ? "权益已补发" : "订单已入账");
    closeModal();
    return renderOrders();
  }).catch(function (err) { toast(err.message); })
    .finally(function () { button.disabled = false; });
}

function openOrderDetail(id) {
  api("/admin/api/orders/" + id + "/timeline").then(function (data) {
    var item = data.order;
    var body = detailList({
      "ID": item.id,
      "APP": item.appId,
      "用户": item.userId,
      "设备": item.deviceId,
      "套餐": item.packageId,
      "订单号": item.orderNo,
      "金额(元)": yuanText(item.amountCents),
      "支付渠道": item.payChannel,
      "支付提供方": item.payProvider,
      "状态": item.payStatus === "PENDING" && item.manualPaymentReportedAt ? "已提交付款，待核对" : labelOf(item.payStatus),
      "交易号": item.tradeNo,
      "渠道订单号": item.channelOrderNo,
      "回调次数": item.callbackCount,
      "退款金额(元)": yuanText(item.refundedAmountCents),
      "支付时间": item.paidAt,
      "用户提交付款时间": item.manualPaymentReportedAt,
      "过期时间": item.expireAt,
      "关闭时间": item.closedAt,
      "关闭原因": item.closeReason,
      "会员状态": data.member ? data.member.status : "-"
    }) + sectionBlock("订单时间线", compactTable([
      { title: "时间", key: "happenedAt" },
      { title: "事件", key: "title" },
      { title: "状态", render: function (r) { return badge(r.status); } },
      { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } },
      { title: "说明", key: "description" }
    ], data.items));
    openModal("订单详情", body,
      '<button class="secondary" type="button" onclick="copyEncodedText(\'' + encodeURIComponent(item.orderNo || "") + '\')">复制订单号</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function markPaid(id) {
  openRiskConfirm("确认收款", "请先核对实际到账金额。确认后会发放订单权益。", "确认收款", function (reason) {
    api("/admin/api/orders/" + id + "/mark-paid", {
      method: "POST",
      body: { tradeNo: "MANUAL-" + Date.now(), confirmReason: reason }
    }).then(function () {
      toast("已确认收款");
      closeModal();
      renderOrders(currentPage("orders"));
    }).catch(function (err) { toast(err.message); });
  });
}

function closeOrder(id) {
  openRiskConfirm("确认关闭订单", "用户已提交付款时，请先核对实际到账情况。关闭后将停止处理本订单。", "确认关闭", function (reason) {
    api("/admin/api/orders/" + id + "/close", {
      method: "POST",
      body: { reason: reason, confirmReason: reason }
    }).then(function () {
      toast("订单已关闭");
      closeModal();
      renderOrders(currentPage("orders"));
    }).catch(function (err) { toast(err.message); });
  });
}

function renderRefunds(page) {
  if (typeof page === "number") setPage("refunds", page);
  page = currentPage("refunds");
  var filters = queryFilters("refunds");
  var currentApp = filters.appId || "";
  return api("/admin/api/refunds?appId=" + encodeURIComponent(currentApp) + "&page=" + page + "&size=20").then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<div class="toolbar">' +
      '<button type="button" onclick="openRefundCreate()">申请退款</button>' +
      '<button class="secondary" type="button" onclick="exportRefunds()">导出</button>' +
      "</div>";
    $("refunds").innerHTML = panel("筛选与操作", filterBar) + '<div style="height:12px"></div>' +
      panel("退款列表", table([
        { title: "ID", key: "id" },
        { title: "退款号", key: "refundNo" },
        { title: "订单 ID", key: "orderId" },
        { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        { title: "原因", key: "reason" },
        {
          title: "操作",
          render: function (r) {
            var actions = '<button class="small" onclick="openRefundDetail(' + r.id + ')">详情</button>';
            if (r.status === "PENDING") actions += '<button class="small" onclick="channelRefund(' + r.id + ')">原路退款</button>';
            return '<div class="actions">' +
              actions +
              '<button class="small" onclick="refundOk(' + r.id + ')">成功</button>' +
              '<button class="small danger" onclick="refundFail(' + r.id + ')">失败</button>' +
              '</div>';
          }
        }
      ], rows)) +
      renderPager("refunds", pageMeta(data), "renderRefunds");
  });
}

function openRefundCreate() {
  openModal("申请退款", '<div class="form-grid">' +
    input("refundOrderId", "订单 ID") +
    input("refundAmount", "金额(元)", "", { required: true, type: "number", hint: "单位：元" }) +
    textarea("refundReason", "原因", "人工退款", { required: false }) +
    "</div>",
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button type="button" onclick="saveRefundCreate()">申请</button>');
}

function saveRefundCreate() {
  api("/admin/api/refunds", {
    method: "POST",
    body: {
      orderId: Number($("refundOrderId").value),
      amountCents: centsFromYuanInput($("refundAmount").value) || 0,
      reason: $("refundReason").value
    }
  }).then(function () {
    toast("退款已申请");
    closeModal();
    renderRefunds(currentPage("refunds"));
  }).catch(function (err) { toast(err.message); });
}

function openRefundDetail(id) {
  api("/admin/api/refunds?appId=" + encodeURIComponent(queryFilters("refunds").appId || "") + "&page=0&size=100").then(function (data) {
    var item = findById(pageContent(data), id);
    if (!item) throw new Error("退款不存在");
    openModal("退款详情", detailList({
      "ID": item.id,
      "APP": item.appId,
      "订单 ID": item.orderId,
      "退款号": item.refundNo,
      "金额(元)": yuanText(item.amountCents),
      "原因": item.reason,
      "状态": item.status,
      "渠道退款号": item.channelRefundNo,
      "处理时间": item.processedAt
    }), '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function channelRefund(id) {
  openRiskConfirm("确认原路退款", "将调用支付渠道退款接口，成功后会自动确认退款并调整会员。", "确认退款", function (reason) {
    api("/admin/api/refunds/" + id + "/channel-refund", { method: "POST", body: { confirmReason: reason } }).then(function () {
      toast("渠道退款已处理");
      closeModal();
      renderRefunds(currentPage("refunds"));
    }).catch(function (err) { toast(err.message); });
  });
}

function refundOk(id) {
  openRiskConfirm("确认退款成功", "这会把退款单标记为成功，并累计订单已退款金额。", "确认成功", function (reason) {
    api("/admin/api/refunds/" + id + "/mark-success", {
      method: "POST",
      body: { channelRefundNo: "MANUAL-REFUND-" + Date.now(), confirmReason: reason }
    }).then(function () {
      toast("退款成功");
      closeModal();
      renderRefunds(currentPage("refunds"));
    }).catch(function (err) { toast(err.message); });
  });
}

function refundFail(id) {
  openRiskConfirm("确认退款失败", "这会把退款单标记为失败，后续如需退款需重新申请。", "确认失败", function (reason) {
    api("/admin/api/refunds/" + id + "/mark-failed", { method: "POST", body: { confirmReason: reason } }).then(function () {
      toast("退款失败已记录");
      closeModal();
      renderRefunds(currentPage("refunds"));
    }).catch(function (err) { toast(err.message); });
  });
}

function renderCallbacks(page) {
  if (typeof page === "number") setPage("callbacks", page);
  page = currentPage("callbacks");
  return loadApps().then(function (apps) {
    var filters = queryFilters("callbacks");
    var currentApp = filters.appId || "";
    var orderId = filters.orderId || "";
    setFilters("callbacks", { orderId: orderId });
    var qs = ["page=" + page, "size=20"];
    if (currentApp) qs.push("appId=" + encodeURIComponent(currentApp));
    if (orderId) qs.push("orderId=" + encodeURIComponent(orderId));
    return api("/admin/api/payment-callbacks?" + qs.join("&")).then(function (data) {
      var rows = pageContent(data);
      var filterBar = '<div class="toolbar">' +
        input("callbackOrderFilter", "订单 ID", orderId) +
        '<button class="secondary" type="button" onclick="applyCallbackFilter()">筛选</button>' +
        '<button class="secondary" type="button" onclick="exportCallbacks()">导出</button>' +
        "</div>";
      $("callbacks").innerHTML = panel("", filterBar) + '<div style="height:12px"></div>' +
        panel("回调列表", table([
          { title: "ID", key: "id" },
          { title: "APP", key: "appId" },
          { title: "订单 ID", key: "orderId" },
          { title: "渠道", render: function (r) { return formatValue(r.payChannel); } },
          { title: "提供方", key: "payProvider" },
          { title: "交易号", key: "tradeNo" },
          { title: "验签", render: function (r) { return badge(r.verifyStatus); } },
          { title: "处理", render: function (r) { return badge(r.processStatus); } },
          { title: "时间", key: "createdAt" },
          { title: "操作", render: function (r) { return '<button class="small" onclick="openCallbackDetail(' + r.id + ')">详情</button>'; } }
        ], rows)) +
        renderPager("callbacks", pageMeta(data), "renderCallbacks");
    });
  });
}

function applyCallbackFilter() {
  setFilters("callbacks", {
    orderId: $("callbackOrderFilter").value
  });
  renderCallbacks(0);
}

function openCallbackDetail(id) {
  var filters = queryFilters("callbacks");
  var qs = ["page=0", "size=100"];
  if (filters.appId) qs.push("appId=" + encodeURIComponent(filters.appId));
  if (filters.orderId) qs.push("orderId=" + encodeURIComponent(filters.orderId));
  api("/admin/api/payment-callbacks?" + qs.join("&")).then(function (data) {
    var item = findById(pageContent(data), id);
    if (!item) throw new Error("回调日志不存在");
    openModal("回调详情", detailList({
      "ID": item.id,
      "APP": item.appId,
      "订单 ID": item.orderId,
      "支付渠道": item.payChannel,
      "支付提供方": item.payProvider,
      "交易号": item.tradeNo,
      "验签状态": item.verifyStatus,
      "处理状态": item.processStatus,
      "错误": item.errorMessage,
      "原始内容": item.rawPayload,
      "创建时间": item.createdAt
    }), '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function renderLaunches(page) {
  if (typeof page === "number") setPage("launches", page);
  page = currentPage("launches");
  var filters = queryFilters("launches");
  return api("/admin/api/launch-records" + queryString({ appId: filters.appId, keyword: filters.keyword, page: page, size: 20 })).then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<form class="toolbar" onsubmit="event.preventDefault(); applyLaunchFilter()">' +
      input("launchKeyword", "用户 ID、设备 ID 或设备码", filters.keyword || "", {required: false, type: "search"}) +
      '<button class="secondary" type="submit">搜索</button>' +
      '<button class="secondary" type="button" onclick="exportLaunches()">导出</button></form>';
    $("launches").innerHTML = panel("", filterBar) + '<div style="height:12px"></div>' +
      panel("启动记录", table([
        { title: "ID", key: "id" },
        { title: "APP", key: "appId" },
        { title: "设备 ID", key: "deviceId" },
        { title: "用户 ID", key: "userId" },
        { title: "平台", key: "platform" },
        { title: "分支", key: "branch" },
        { title: "渠道", key: "channel" },
        { title: "环境", key: "platformEnvironment" },
        { title: "版本名", key: "versionName" },
        { title: "版本号", key: "versionCode" },
        { title: "版本", key: "version" },
        { title: "网络", key: "networkType" },
        { title: "事件", render: function (r) { return launchEventLabel(r); } },
        { title: "开始时间", render: function (r) { return formatDateTime(r.sessionStartAt || r.createdAt); } },
        { title: "结束时间", render: function (r) { return formatDateTime(r.sessionEndAt); } },
        { title: "时长", render: function (r) { return formatDuration(r.durationSeconds); } },
        { title: "操作", render: function (r) { return '<button class="small" onclick="openLaunchDetail(' + r.id + ')">详情</button>'; } }
      ], rows)) +
      renderPager("launches", pageMeta(data), "renderLaunches");
  });
}

function launchEventLabel(record) {
  var text = formatValue(record.eventType);
  if (record.eventType === "LAUNCH" && record.sessionId) {
    return '<span title="会话 ID：' + escapeHtml(record.sessionId) + '">' + text + '</span>';
  }
  return text;
}

function applyLaunchFilter() {
  setFilters("launches", { keyword: $("launchKeyword").value.trim() });
  renderLaunches(0);
}

function openLaunchDetail(id) {
  api("/admin/api/launch-records/" + id).then(function (item) {
    var details = {
      "ID": item.id,
      "APP": item.appId,
      "设备 ID": item.deviceId,
      "用户 ID": item.userId,
      "平台": item.platform,
      "分支": item.branch,
      "渠道": item.channel,
      "环境": item.platformEnvironment,
      "版本名": item.versionName,
      "版本号": item.versionCode,
      "版本": item.version,
      "网络": item.networkType,
      "IP": item.ipAddress,
      "事件": item.eventType,
      "开始时间": formatDateTime(item.sessionStartAt || item.createdAt),
      "结束时间": formatDateTime(item.sessionEndAt),
      "使用时长": formatDuration(item.durationSeconds),
      "内容": item.eventData,
      "记录时间": formatDateTime(item.createdAt)
    };
    if (item.eventType === "LAUNCH" && item.sessionId) details["会话 ID"] = item.sessionId;
    openModal("启动详情", detailList(details), '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function renderAdapterReports(page) {
  if (typeof page === "number") setPage("adapter", page);
  page = currentPage("adapter");
  var filters = queryFilters("adapter");
  var currentApp = filters.appId || "";
  setFilters("adapter", {
        sourceId: filters.sourceId || ""
  });
  var qs = ["page=" + page, "size=20"];
  if (currentApp) qs.push("appId=" + encodeURIComponent(currentApp));
  if (filters.sourceId) qs.push("sourceId=" + encodeURIComponent(filters.sourceId));
  return api("/admin/api/adapter-reports?" + qs.join("&")).then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<div class="toolbar">' +
      input("adapterSourceFilter", "来源 ID", filters.sourceId || "") +
      '<button class="secondary" type="button" onclick="applyAdapterFilter()">筛选</button>' +
      '<button class="secondary" type="button" onclick="exportAdapterReports()">导出</button>' +
      "</div>";
    $("adapter").innerHTML = panel("", filterBar) + '<div style="height:12px"></div>' +
      panel("适配上报", table([
        { title: "ID", key: "id" },
        { title: "APP", key: "appId" },
        { title: "来源", key: "sourceId" },
        { title: "类型", key: "reportType" },
        { title: "状态", render: function (r) { return badge(r.status); } },
        { title: "时间", key: "createdAt" },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openAdapterDetail(' + r.id + ')">详情</button>' +
              '<button class="small" onclick="markAdapterProcessed(' + r.id + ')">处理完成</button>' +
              '<button class="small danger" onclick="markAdapterFailed(' + r.id + ')">失败</button>' +
              '</div>';
          }
        }
      ], rows)) +
      renderPager("adapter", pageMeta(data), "renderAdapterReports");
  });
}

function applyAdapterFilter() {
  setFilters("adapter", {
    sourceId: $("adapterSourceFilter").value
  });
  renderAdapterReports(0);
}

function openAdapterDetail(id) {
  api("/admin/api/adapter-reports/" + id).then(function (item) {
    openModal("适配上报详情", detailList({
      "ID": item.id,
      "APP": item.appId,
      "来源 ID": item.sourceId,
      "类型": item.reportType,
      "状态": item.status,
      "内容": item.payload,
      "时间": item.createdAt
    }), '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function markAdapterProcessed(id) {
  api("/admin/api/adapter-reports/" + id + "/mark-processed", { method: "POST" }).then(function () {
    toast("已标记处理完成");
    renderAdapterReports(currentPage("adapter"));
  }).catch(function (err) { toast(err.message); });
}

function markAdapterFailed(id) {
  api("/admin/api/adapter-reports/" + id + "/mark-failed", { method: "POST" }).then(function () {
    toast("已标记失败");
    renderAdapterReports(currentPage("adapter"));
  }).catch(function (err) { toast(err.message); });
}

function logSearchLabel() {
  return {
    "admin-operations": "管理员 ID",
    "app-logins": "用户 ID、手机号或设备码",
    "launches": "用户 ID、设备 ID 或设备码",
    "payment-events": "订单 ID"
  }[state.logTab];
}

function logSearchParams(type) {
  var filters = queryFilters("logs");
  var params = { appId: filters.appId };
  if (filters.keyword && (type === "admin-operations" || type === "payment-events")) {
    params[type === "admin-operations" ? "adminId" : "orderId"] = filters.keyword;
  } else {
    params.keyword = filters.keyword;
  }
  return params;
}

function renderLogs(page) {
  if (typeof page === "number") setPage("logs", page);
  page = currentPage("logs");
  var filters = queryFilters("logs");
  var bar = '<form class="toolbar" onsubmit="event.preventDefault(); applyLogFilter()">'  +
    select("logTab", "日志类型", [
      { value: "admin-operations", label: "后台操作" },
      { value: "app-logins", label: "APP 登录" },
      { value: "launches", label: "启动日志" },
      { value: "payment-events", label: "支付事件" }
    ], state.logTab) +
    input("logKeyword", logSearchLabel(), filters.keyword || "", {required: false, type: "search"}) +
    '<button class="secondary" type="submit">搜索</button>' +
    '<button class="secondary" type="button" onclick="exportLogs()">导出</button></form>';
  $("logs").innerHTML = panel("", bar) + '<div style="height:12px"></div>' +
    panel("日志列表", '<div id="logTable"></div>' + '<div id="logPager"></div>');
  $("logTab").onchange = function () {
    state.logTab = this.value;
    setFilters("logs", {});
    renderLogs(0);
  };
  return loadLogData(page);
}

function applyLogFilter() {
  setFilters("logs", { keyword: $("logKeyword").value.trim() });
  renderLogs(0);
}

function loadLogData(page) {
  var qs = queryString(Object.assign(logSearchParams(state.logTab), { page: page, size: 20 }));
  var pathMap = {
    "admin-operations": "/admin/api/logs/admin-operations",
    "app-logins": "/admin/api/logs/app-logins",
    "launches": "/admin/api/logs/launches",
    "payment-events": "/admin/api/logs/payment-events"
  };
  return api(pathMap[state.logTab] + qs).then(function (data) {
    var rows = pageContent(data);
    var columnsMap = {
      "admin-operations": [
        { title: "时间", key: "createdAt" },
        { title: "管理员", key: "adminId" },
        { title: "用户名", key: "username" },
        { title: "操作", key: "operationType" },
        { title: "URI", key: "requestUri" },
        { title: "结果", render: function (r) { return badge(r.resultStatus); } },
        { title: "操作", render: function (r) { return logDetailButton("admin-operations", r.id); } }
      ],
      "app-logins": [
        { title: "时间", key: "createdAt" },
        { title: "APP", key: "appId" },
        { title: "手机号", key: "mobile" },
        { title: "用户 ID", key: "userId" },
        { title: "结果", render: function (r) { return badge(r.resultStatus); } },
        { title: "操作", render: function (r) { return logDetailButton("app-logins", r.id); } }
      ],
      "launches": [
        { title: "时间", key: "createdAt" },
        { title: "APP", key: "appId" },
        { title: "设备", key: "deviceId" },
        { title: "用户", key: "userId" },
        { title: "事件", key: "eventType" },
        { title: "版本", key: "version" },
        { title: "操作", render: function (r) { return logDetailButton("launches", r.id); } }
      ],
      "payment-events": [
        { title: "时间", key: "createdAt" },
        { title: "APP", key: "appId" },
        { title: "订单", key: "orderId" },
        { title: "事件", key: "eventType" },
        { title: "操作方", key: "operatorType" },
        { title: "金额(元)", render: function (r) { return formatMoney(r.amountCents); } },
        { title: "操作", render: function (r) { return logDetailButton("payment-events", r.id); } }
      ]
    };
    $("logTable").innerHTML = table(columnsMap[state.logTab], rows);
    $("logPager").innerHTML = renderPager("logs", pageMeta(data), "renderLogs");
    return null;
  }).catch(function (err) { toast(err.message); });
}

function logDetailButton(type, id) {
  return '<button class="small" onclick="openLogDetail(\'' + type + '\',' + id + ')">详情</button>';
}

function openLogDetail(type, id) {
  var qs = queryString(Object.assign(logSearchParams(type), { page: Math.floor(currentPage("logs") / 5), size: 100 }));
  var pathMap = {
    "admin-operations": "/admin/api/logs/admin-operations",
    "app-logins": "/admin/api/logs/app-logins",
    "launches": "/admin/api/logs/launches",
    "payment-events": "/admin/api/logs/payment-events"
  };
  api(pathMap[type] + qs).then(function (data) {
    var item = findById(pageContent(data), id);
    if (!item) throw new Error("日志不存在");
    var details = {
      "ID": item.id,
      "时间": item.createdAt,
      "APP": item.appId
    };
    if (type === "admin-operations") {
      details["管理员 ID"] = item.adminId;
      details["用户名"] = item.username;
      details["操作"] = item.operationType;
      details["URI"] = item.requestUri;
      details["方法"] = item.requestMethod;
      details["结果"] = item.resultStatus;
      details["参数"] = item.requestBody;
      details["错误"] = item.errorMessage;
    } else if (type === "app-logins") {
      details["手机号"] = item.mobile;
      details["用户 ID"] = item.userId;
      details["登录类型"] = item.loginType;
      details["设备 ID"] = item.deviceId;
      details["设备码"] = item.deviceCode;
      details["IP"] = item.ipAddress;
      details["UA"] = item.userAgent;
      details["结果"] = item.resultStatus;
      details["错误"] = item.errorMessage;
    } else if (type === "launches") {
      details["设备 ID"] = item.deviceId;
      details["用户 ID"] = item.userId;
      details["平台"] = item.platform;
      details["版本"] = item.version;
      details["网络"] = item.networkType;
      details["IP"] = item.ipAddress;
      details["事件"] = item.eventType;
      details["内容"] = item.eventData;
    } else if (type === "payment-events") {
      details["订单 ID"] = item.orderId;
      details["事件"] = item.eventType;
      details["支付渠道"] = item.payChannel;
      details["支付提供方"] = item.payProvider;
      details["金额(元)"] = item.amountCents;
      details["交易号"] = item.tradeNo;
      details["操作方"] = item.operatorType;
      details["操作方 ID"] = item.operatorId;
      details["内容"] = item.eventData;
    }
    openModal("日志详情", detailList(details), '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function exportPaymentConfigs() {
  var f = queryFilters("paymentConfigs");
  exportCsv("/admin/api/exports/payment-configs" + queryString({
    appId: f.appId,
    payChannel: f.payChannel,
    status: f.status,
    limit: 5000
  }), "payment-configs.csv");
}

function exportNotificationConfigs(type) {
  var viewKey = notificationViewKey(type);
  var f = queryFilters(viewKey);
  exportCsv("/admin/api/exports/notification-configs" + queryString({
    channelType: type,
    providerCode: f.providerCode,
    status: f.status,
    limit: 5000
  }), (type === "SMS" ? "sms-configs.csv" : "email-configs.csv"));
}

function exportPackages() {
  var f = queryFilters("packages");
  exportCsv("/admin/api/exports/packages" + queryString({ appId: f.appId, limit: 5000 }), "packages.csv");
}

function exportUsers() {
  var f = queryFilters("users");
  exportCsv("/admin/api/exports/users" + queryString({
    appId: f.appId,
    keyword: f.keyword,
    mobile: f.mobile,
    username: f.username,
    limit: 5000
  }), "users.csv");
}

function toggleDeviceBlacklist(id, status) {
  var blacklisted = status === "BLACKLISTED";
  var title = blacklisted ? "确认解除设备黑名单" : "确认拉黑设备";
  var message = blacklisted ? "解除后设备可以重新注册、启动和刷新登录。"
    : "拉黑后该设备无法注册、启动、刷新登录，且该设备的 refresh token 会被撤销。";
  openRiskConfirm(title, message, blacklisted ? "确认解除" : "确认拉黑", function () {
    api("/admin/api/devices/" + id + "/" + (blacklisted ? "unblacklist" : "blacklist"), { method: "POST" }).then(function () {
      toast(blacklisted ? "设备已解除拉黑" : "设备已拉黑");
      closeModal();
      renderDevices(currentPage("devices"));
    }).catch(function (err) { toast(err.message); });
  });
}

function exportBindings() {
  var f = queryFilters("bindings");
  exportCsv("/admin/api/exports/user-bindings" + queryString({
    appId: f.appId,
    userId: f.userId,
    status: f.status,
    limit: 5000
  }), "user-bindings.csv");
}

function exportDevices() {
  var f = queryFilters("devices");
  exportCsv("/admin/api/exports/devices" + queryString({
    appId: f.appId,
    keyword: f.keyword,
    limit: 5000
  }), "devices.csv");
}

function exportMembers() {
  var f = queryFilters("members");
  exportCsv("/admin/api/exports/members" + queryString({ appId: f.appId, limit: 5000 }), "members.csv");
}

function exportOrders() {
  var f = queryFilters("orders");
  exportCsv("/admin/api/exports/orders" + queryString({ appId: f.appId, keyword: f.keyword, limit: 5000 }), "orders.csv");
}

function exportRefunds() {
  var f = queryFilters("refunds");
  exportCsv("/admin/api/exports/payment-refunds" + queryString({ appId: f.appId, limit: 5000 }), "payment-refunds.csv");
}

function exportCallbacks() {
  var f = queryFilters("callbacks");
  exportCsv("/admin/api/exports/payment-callbacks" + queryString({
    appId: f.appId,
    orderId: f.orderId,
    limit: 5000
  }), "payment-callbacks.csv");
}

function exportLaunches() {
  var f = queryFilters("launches");
  exportCsv("/admin/api/exports/launch-records" + queryString({
    appId: f.appId,
    keyword: f.keyword,
    limit: 5000
  }), "launch-records.csv");
}

function exportAdapterReports() {
  var f = queryFilters("adapter");
  exportCsv("/admin/api/exports/adapter-reports" + queryString({
    appId: f.appId,
    sourceId: f.sourceId,
    limit: 5000
  }), "adapter-reports.csv");
}

function exportLogs() {
  var pathMap = {
    "admin-operations": "/admin/api/exports/logs/admin-operations",
    "app-logins": "/admin/api/exports/logs/app-logins",
    "launches": "/admin/api/exports/logs/launches",
    "payment-events": "/admin/api/exports/logs/payment-events"
  };
  exportCsv(pathMap[state.logTab] + queryString(Object.assign(logSearchParams(state.logTab), { limit: 5000 })), state.logTab + ".csv");
}

function exportAdmins() {
  var f = queryFilters("admins");
  exportCsv("/admin/api/exports/admin-users" + queryString({
    username: f.username,
    limit: 5000
  }), "admin-users.csv");
}

function passwordFields() {
  return '<div class="form-grid">' +
    input("ownOldPassword", "当前密码", "", "password") +
    input("ownNewPassword", "新密码", "", { type: "password", hint: "建议 12–64 位，含大小写字母、数字和特殊字符" }) +
    '</div>';
}

function openOwnPassword() {
  openModal("修改密码", passwordFields(),
    '<button type="button" onclick="changeOwnPassword()">保存新密码</button>');
}

function renderAdmins(page) {
  var me = state.profile;
  var passwordAction = '<button class="secondary" type="button" onclick="openOwnPassword()">修改密码</button>';
  var warning = me.defaultPasswordWarning ? panel("当前账号仍使用初始密码，请尽快修改",
    passwordFields() + '<button type="button" onclick="changeOwnPassword()">修改密码</button>') +
    '<div style="height:12px"></div>' : "";
  if (!isSuperAdmin()) {
    $("admins").innerHTML = warning + panel("我的账号", '<div class="toolbar"><strong>' +
      escapeHtml(me.username) + '</strong><span>' + adminRoleLabel(me.role) + '</span>' +
      (me.defaultPasswordWarning ? "" : passwordAction) +
      (me.role === "WEBSITE_ADMIN" ? '<a href="/admin/">进入官网运营中心 →</a>' : "") + '</div>');
    return Promise.resolve();
  }
  if (typeof page === "number") setPage("admins", page);
  page = currentPage("admins");
  var filters = queryFilters("admins");
  setFilters("admins", { username: filters.username || "" });
  var qs = ["page=" + page, "size=20"];
  if (filters.username) qs.push("username=" + encodeURIComponent(filters.username));
  return api("/admin/api/admin-users?" + qs.join("&")).then(function (data) {
    var rows = pageContent(data);
    var filterBar = '<div class="toolbar">' +
      input("adminUsernameFilter", "用户名", filters.username || "") +
      '<button class="secondary" type="button" onclick="applyAdminFilter()">筛选</button>' +
      '</div>';
    $("admins").innerHTML =
      warning +
      panel("", filterBar) +
      '<div style="height:12px"></div>' +
      panelTitleActions("管理员列表",
        (me.defaultPasswordWarning ? "" : passwordAction) +
        '<button type="button" onclick="openAdminCreate()">新建管理员</button>' +
        '<button class="secondary" type="button" onclick="exportAdmins()">导出</button>') +
      table([
        { title: "ID", key: "id" },
        { title: "用户名", key: "username" },
        { title: "显示名", key: "displayName" },
        { title: "角色", render: function (row) { return adminRoleLabel(row.role); } },
        { title: "状态", render: function (r) { return badge(r.status); } },
        { title: "最后登录", key: "lastLoginAt" },
        { title: "创建时间", key: "createdAt" },
        {
          title: "操作",
          render: function (r) {
            return '<div class="actions">' +
              '<button class="small" onclick="openAdminEdit(' + r.id + ')">编辑</button>' +
              (r.id === me.adminId ? '<span class="muted">当前账号</span>' :
              '<button class="small" onclick="toggleAdminUser(' + r.id + ', \'' + r.status + '\')">启停</button>' +
              '<button class="small danger" onclick="openAdminResetPassword(' + r.id + ')">重置密码</button>') +
              '</div>';
          }
        }
      ], rows) +
      renderPager("admins", pageMeta(data), "renderAdmins") +
      '</div>';
  });
}

function applyAdminFilter() {
  setFilters("admins", { username: $("adminUsernameFilter").value });
  renderAdmins(0);
}

function openAdminCreate() {
  openModal("新建管理员", '<div class="form-grid">' +
    input("adminUsername", "用户名") +
    input("adminDisplayName", "显示名") +
    select("adminRole", "角色", adminRoles, "BACKEND_ADMIN") +
    input("adminPassword", "初始密码", "", { type: "password", hint: "建议 12–64 位，含大小写字母、数字和特殊字符" }) +
    '</div><div id="permissionEditor"></div>',
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button type="button" onclick="createAdminUser()">创建</button>');
  bindPermissionEditor([]);
}

function createAdminUser() {
  api("/admin/api/admin-users", {
    method: "POST",
    body: {
      username: $("adminUsername").value.trim(),
      displayName: $("adminDisplayName").value.trim(),
      role: $("adminRole").value,
      permissions: selectedPermissions(),
      password: $("adminPassword").value
    }
  }).then(function () {
    toast("管理员已创建");
    closeModal();
    renderAdmins(0);
  }).catch(function (err) { toast(err.message); });
}

function openAdminEdit(id) {
  api("/admin/api/admin-users/" + id).then(function (item) {
    openModal("编辑管理员", '<div class="form-grid">' +
      input("editAdminUsername", "登录账号", item.username, { required: true }) +
      input("editAdminDisplayName", "显示名", item.displayName) +
      (item.id === state.profile.adminId ? '<p class="muted">当前账号为超级管理员，修改登录账号后需重新登录。</p>' :
        select("editAdminRole", "角色", adminRoles, item.role)) +
      '</div>' + (item.id === state.profile.adminId ? "" : '<div id="permissionEditor"></div>'),
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="saveAdminEdit(' + id + ')">保存</button>');
    bindPermissionEditor(item.permissions);
  }).catch(function (err) { toast(err.message); });
}

function saveAdminEdit(id) {
  api("/admin/api/admin-users/" + id, {
    method: "PUT",
    body: {
      username: $("editAdminUsername").value.trim(),
      displayName: $("editAdminDisplayName").value.trim(),
      permissions: $("editAdminRole") ? selectedPermissions() : undefined,
      role: $("editAdminRole") ? $("editAdminRole").value : state.profile.role
    }
  }).then(function (updated) {
    if (id === state.profile.adminId && updated.username !== state.profile.username) {
      logout();
      $("username").value = updated.username;
      $("loginError").textContent = "登录账号已更新，请重新登录";
      return;
    }
    toast("管理员已更新");
    closeModal();
    renderAdmins(currentPage("admins"));
  }).catch(function (err) { toast(err.message); });
}

function toggleAdminUser(id, status) {
  api("/admin/api/admin-users/" + id + "/status", {
    method: "PATCH",
    body: { status: status === "ENABLED" ? "DISABLED" : "ENABLED" }
  }).then(function () {
    toast("管理员状态已更新");
    renderAdmins(currentPage("admins"));
  }).catch(function (err) { toast(err.message); });
}

function openAdminResetPassword(id) {
  openModal("重置管理员密码", '<div class="form-grid">' +
    input("resetAdminPassword", "新密码", "", { type: "password", hint: "建议 12–64 位，含大小写字母、数字和特殊字符" }) +
    '</div>',
    '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
    '<button class="danger" type="button" onclick="saveAdminResetPassword(' + id + ')">重置</button>');
}

function saveAdminResetPassword(id) {
  api("/admin/api/admin-users/" + id + "/reset-password", {
    method: "POST",
    body: { newPassword: $("resetAdminPassword").value }
  }).then(function () {
    toast("密码已重置");
    closeModal();
  }).catch(function (err) { toast(err.message); });
}

function openMustChangePasswordModal(message) {
  openModal("必须修改默认密码", '<p class="muted">' + escapeHtml(message || "默认管理员密码必须先修改") + '</p><div class="form-grid">' +
    input("ownOldPassword", "当前密码", "", "password") +
    input("ownNewPassword", "新密码", "", { type: "password", hint: "建议 12–64 位，含大小写字母、数字和特殊字符" }) +
    '</div>',
    '<button type="button" onclick="changeOwnPassword()">修改密码</button>');
}

function changeOwnPassword() {
  api("/admin/api/admin-users/me/change-password", {
    method: "POST",
    body: {
      oldPassword: $("ownOldPassword").value,
      newPassword: $("ownNewPassword").value
    }
  }).then(function () {
    toast("密码已修改，请重新登录");
    window.setTimeout(logout, 900);
  }).catch(function (err) { toast(err.message); });
}

var platformPolicyCategories = ["AI", "PAYMENT", "SMS", "EMAIL", "CAPTCHA"];

function policyDefaultJson(category) {
  if (category === "PAYMENT") return '{"defaultPayChannel":"ALIPAY"}';
  if (category === "SMS") return '{"cooldownSeconds":60,"expireMinutes":5}';
  if (category === "CAPTCHA") return '{"ttlSeconds":300,"length":6,"maxAttempts":5,"debugReturnCode":false}';
  if (category === "AI") return '{"defaultModel":"","dailyLimitUnits":0}';
  return '{}';
}

function renderPlatformPolicies() {
  return Promise.resolve().then(function () {
    var currentApp = state.appScope;
    if (!currentApp) {
      $("platformPolicies").innerHTML = panel("APP 覆盖策略", '<p class="muted">请在右上角选择 APP</p>');
      return;
    }
    return api("/admin/api/app-platform-policies?appId=" + encodeURIComponent(currentApp)).then(function (rows) {
      rows = rows || [];
      $("platformPolicies").innerHTML =
        panelTitleActions("APP 覆盖策略",
          '<button type="button" onclick="openPlatformPolicyUpsert()">配置策略</button>') +
        table([
          { title: "类别", render: function (r) { return labelOf(r.category); } },
          { title: "供应商/默认项", key: "providerCode" },
          { title: "策略", key: "policyJson" },
          { title: "普通配置", key: "configJson" },
          { title: "敏感配置", render: function (r) { return r.credentialConfigured ? "已配置" : "未配置"; } },
          { title: "状态", render: function (r) { return badge(r.enabled ? "ENABLED" : "DISABLED"); } },
          { title: "操作", render: function (r) { return '<div class="actions"><button class="small" onclick="openPlatformPolicyUpsert(\'' + r.category + '\')">编辑</button></div>'; } }
        ], rows) + '</div>';
    });
  }).catch(function (err) { toast(err.message); });
}

function openPlatformPolicyUpsert(category) {
  loadApps().then(function (apps) {
    var currentApp = state.appScope;
    if (!currentApp) { toast("请先选择 APP"); return; }
    return api("/admin/api/app-platform-policies?appId=" + encodeURIComponent(currentApp)).then(function (rows) {
      if (state.appScope !== currentApp) return;
      var safeCategory = category || "SMS";
      function policyFor(value) {
        return (rows || []).find(function (row) { return row.category === value; }) || {};
      }
      var item = policyFor(safeCategory);
      openModal(category ? "编辑 APP 覆盖策略" : "配置 APP 覆盖策略", '<div class="form-grid">' +
        select("policyAppId", "APP", apps.map(function (a) { return { value: a.appId, label: a.appId + " / " + a.appName }; }), currentApp) +
        select("policyCategory", "类别", platformPolicyCategories.map(optionOf), safeCategory) +
        checkbox("policyEnabled", "启用", item.enabled !== false) +
        input("policyProvider", "供应商/默认提供方", item.providerCode || "", { required: false }) +
        textarea("policyPolicyJson", "策略 JSON", item.policyJson || policyDefaultJson(safeCategory), { required: false }) +
        textarea("policyConfigJson", "普通配置 JSON", item.configJson || "{}", { required: false }) +
        textarea("policyCredentialJson", "敏感配置 JSON（留空不修改）", "", { required: false }) +
        '</div>', '<button class="secondary" type="button" onclick="closeModal()">取消</button><button type="button" onclick="savePlatformPolicy()">保存</button>');
      var categoryField = $("policyCategory");
      categoryField.disabled = !!category;
      categoryField.addEventListener("change", function () {
        var selected = policyFor(categoryField.value);
        $("policyEnabled").checked = selected.enabled !== false;
        $("policyProvider").value = selected.providerCode || "";
        $("policyPolicyJson").value = selected.policyJson || policyDefaultJson(categoryField.value);
        $("policyConfigJson").value = selected.configJson || "{}";
        $("policyCredentialJson").value = "";
      });
    });
  }).catch(function (err) { toast(err.message); });
}

function savePlatformPolicy() {
  api("/admin/api/app-platform-policies", {
    method: "POST",
    body: {
      appId: $("policyAppId").value,
      category: $("policyCategory").value,
      enabled: $("policyEnabled").checked,
      providerCode: $("policyProvider").value,
      policyJson: $("policyPolicyJson").value,
      configJson: $("policyConfigJson").value,
      credentialJson: $("policyCredentialJson").value
    }
  }).then(function () {
    toast("APP 覆盖策略已保存");
    closeModal();
    renderPlatformPolicies();
  }).catch(function (err) { toast(err.message); });
}

function renderStorageConfigs() {
  return api("/admin/api/storage").then(function (data) {
    var backend = data.backend || "local";
    var rows = [{
      name: "本地",
      backend: "local",
      status: backend === "local" ? "ENABLED" : "DISABLED",
      path: data.localPath || "./storage",
      resolvedPath: data.resolvedLocalPath || "",
      baseUrl: data.localBaseUrl || ""
    }];
    $("storageConfigs").innerHTML =
      panel("当前存储", detailList({
        "当前后端": backend === "local" ? "本地" : backend,
        "默认路径": data.localPath || "./storage",
        "实际路径": data.resolvedLocalPath || "-",
        "访问地址": data.localBaseUrl || "-",
        "单个配置上限": formatBytes(data.maxConfigFileBytes),
        "单张图片上限": formatBytes(data.maxImageFileBytes),
        "默认用户空间": formatBytes(data.defaultQuotaBytes),
        "默认文件数上限": data.maxFileCount
      })) +
      '<div style="height:12px"></div>' +
      panel("存储后端", table([
        { title: "名称", key: "name" },
        { title: "后端", key: "backend" },
        { title: "状态", render: function (r) { return badge(r.status); } },
        { title: "配置路径", key: "path" },
        { title: "实际路径", key: "resolvedPath" },
        { title: "访问地址", key: "baseUrl" }
      ], rows));
  });
}

function renderSearchPlatforms() {
  return api("/admin/api/search-platforms").then(function (rows) {
    rows = rows || [];
    $("searchPlatforms").innerHTML =
      panelTitleActions("搜索平台列表",
        '<button type="button" onclick="openSearchPlatformCreate()">新建平台</button>') +
      table([
        { title: "编码", key: "providerCode" },
        { title: "名称", key: "displayName" },
        { title: "Base URL", key: "baseUrl" },
        { title: "后台 Base URL", key: "consoleBaseUrl" },
        { title: "状态", render: function (r) { return badge(r.enabled ? "ENABLED" : "DISABLED"); } },
        { title: "操作", render: function (r) {
          return '<div class="actions">' +
            '<button class="small" onclick="openSearchPlatformEdit(' + r.id + ')">编辑</button>' +
            '<button class="small" onclick="toggleSearchPlatform(' + r.id + ', ' + (r.enabled ? "true" : "false") + ')">启停</button>' +
            '<button class="small danger" onclick="deleteSearchPlatform(' + r.id + ')">删除</button>' +
            '</div>';
        } }
      ], rows) + '</div>';
  });
}

function openSearchPlatformCreate() {
  var defaults = searchPlatformDefaults.bocha;
  openModal("新建搜索平台", '<div class="form-grid">' +
    select("searchProviderCode", "支持的平台", Object.keys(searchPlatformDefaults).map(optionOf), "bocha") +
    input("searchProviderName", "显示名称", defaults.displayName) +
    input("searchProviderBaseUrl", "API Base URL", defaults.baseUrl, { required: false }) +
    input("searchProviderConsoleBaseUrl", "控制台 Base URL", defaults.consoleBaseUrl, { required: false }) +
    input("searchProviderEndpointPath", "接口路径", defaults.endpointPath, { required: false }) +
    input("searchProviderDefaultCount", "默认条数", defaults.defaultCount, { required: false, type: "number" }) +
    input("searchProviderTimeoutSeconds", "超时秒数", defaults.timeoutSeconds, { required: false, type: "number" }) +
    input("searchProviderFreshness", "时间范围", defaults.freshness, { required: false }) +
    textarea("searchProviderApiKey", "API Key", "", { required: false }) +
    '</div>', '<button class="secondary" type="button" onclick="closeModal()">取消</button><button type="button" onclick="saveSearchPlatformCreate()">保存</button>');
  bindSearchPlatformDefault();
}

function saveSearchPlatformCreate() {
  api("/admin/api/search-platforms", {
    method: "POST",
    body: {
      providerCode: $("searchProviderCode").value,
      displayName: $("searchProviderName").value,
      baseUrl: $("searchProviderBaseUrl").value,
      consoleBaseUrl: $("searchProviderConsoleBaseUrl").value,
      configJson: searchPlatformConfigJson(),
      credentialJson: searchPlatformCredentialJson()
    }
  }).then(function () {
    closeModal();
    renderSearchPlatforms();
  }).catch(function (err) { toast(err.message); });
}

function openSearchPlatformEdit(id) {
  api("/admin/api/search-platforms/" + id).then(function (item) {
    var config = parseJsonObject(item.configJson || "{}");
    var credential = parseJsonObject(item.credentialJson || "{}");
    var defaults = searchPlatformDefaults[item.providerCode] || searchPlatformDefaults.bocha;
    openModal("编辑搜索平台", '<div class="form-grid">' +
      input("searchProviderCode", "平台编码", item.providerCode) +
      input("searchProviderName", "显示名称", item.displayName) +
      input("searchProviderBaseUrl", "API Base URL", item.baseUrl || "", { required: false }) +
      input("searchProviderConsoleBaseUrl", "控制台 Base URL", item.consoleBaseUrl || "", { required: false }) +
      input("searchProviderEndpointPath", "接口路径", config.endpointPath || defaults.endpointPath || "", { required: false }) +
      input("searchProviderDefaultCount", "默认条数", config.defaultCount || defaults.defaultCount || 10, { required: false, type: "number" }) +
      input("searchProviderTimeoutSeconds", "超时秒数", config.timeoutSeconds || defaults.timeoutSeconds || 30, { required: false, type: "number" }) +
      input("searchProviderFreshness", "时间范围", config.freshness || "", { required: false }) +
      textarea("searchProviderApiKey", "API Key（留空不修改）", credential.apiKey || "", { required: false }) +
      '</div>', '<button class="danger" type="button" onclick="deleteSearchPlatform(' + id + ')">删除</button><button class="secondary" type="button" onclick="closeModal()">取消</button><button type="button" onclick="saveSearchPlatformEdit(' + id + ')">保存</button>');
    var code = $("searchProviderCode"); if (code) code.disabled = true;
  }).catch(function (err) { toast(err.message); });
}

function saveSearchPlatformEdit(id) {
  api("/admin/api/search-platforms/" + id, {
    method: "PUT",
    body: {
      providerCode: $("searchProviderCode").value,
      displayName: $("searchProviderName").value,
      baseUrl: $("searchProviderBaseUrl").value,
      consoleBaseUrl: $("searchProviderConsoleBaseUrl").value,
      configJson: searchPlatformConfigJson(),
      credentialJson: searchPlatformCredentialJson()
    }
  }).then(function () {
    toast("搜索平台配置已更新");
    closeModal();
    renderSearchPlatforms();
  }).catch(function (err) { toast(err.message); });
}

function toggleSearchPlatform(id, enabled) {
  api("/admin/api/search-platforms/" + id + "/status", {
    method: "PATCH",
    body: { enabled: !enabled }
  }).then(function () {
    toast("搜索平台状态已更新");
    renderSearchPlatforms();
  }).catch(function (err) { toast(err.message); });
}

function deleteSearchPlatform(id) {
  if (!confirm("确定删除这个搜索平台配置？")) return;
  api("/admin/api/search-platforms/" + id, { method: "DELETE" }).then(function () {
    toast("搜索平台配置已删除");
    closeModal();
    renderSearchPlatforms();
  }).catch(function (err) { toast(err.message); });
}

function bindSearchPlatformDefault() {
  var provider = $("searchProviderCode");
  if (!provider) return;
  provider.addEventListener("change", function () {
    var d = searchPlatformDefaults[provider.value] || {};
    $("searchProviderName").value = d.displayName || labelOf(provider.value);
    $("searchProviderBaseUrl").value = d.baseUrl || "";
    $("searchProviderConsoleBaseUrl").value = d.consoleBaseUrl || "";
    $("searchProviderEndpointPath").value = d.endpointPath || "";
    $("searchProviderDefaultCount").value = d.defaultCount || 10;
    $("searchProviderTimeoutSeconds").value = d.timeoutSeconds || 30;
    $("searchProviderFreshness").value = d.freshness || "";
    $("searchProviderApiKey").value = "";
  });
}

function searchPlatformConfigJson() {
  return JSON.stringify({
    endpointPath: $("searchProviderEndpointPath").value,
    defaultCount: $("searchProviderDefaultCount").value ? Number($("searchProviderDefaultCount").value) : 10,
    timeoutSeconds: $("searchProviderTimeoutSeconds").value ? Number($("searchProviderTimeoutSeconds").value) : 30,
    freshness: $("searchProviderFreshness").value
  });
}

function searchPlatformCredentialJson() {
  var apiKey = $("searchProviderApiKey").value;
  return apiKey && apiKey.trim() ? JSON.stringify({ apiKey: apiKey }) : "";
}

function renderAiPlatforms() {
  state.showAiUsage = false;
  var target = $('aiConfigs');
  return api('/admin/api/ai-platforms').then(function (platforms) {
    if (!target.isConnected || state.showAiUsage) return;
    platforms = platforms || [];
    var currentApp = state.appScope;
    $('aiConfigs').dataset.usageRequest = '';
    $('aiConfigs').innerHTML = panelTitleActions('AI平台列表', '<button class="secondary" type="button" onclick="renderAiUsage(0)">使用记录</button><button type="button" onclick="openAiPlatformCreate()">新建平台</button>') +
      table([
        { title: '名称', key: 'displayName' },
        { title: '余额', render: function (r) { return '<span id="aiBalance' + r.id + '">-</span>'; } },
        { title: '状态', render: function (r) { return badge(r.enabled ? 'ENABLED' : 'DISABLED'); } },
        { title: '操作', render: function (r) {
          var buttons = '<button class="small" onclick="openAiPlatformEdit(' + r.id + ')">编辑</button>';
          buttons += '<button class="small" onclick="openAiPlatformDetail(' + r.id + ')">详情</button>';
          buttons += '<button class="small" onclick="toggleAiPlatform(' + r.id + ', ' + (r.enabled ? "true" : "false") + ')">启停</button>';
          if (r.providerCode === 'acedata') {
            buttons += '<button class="small secondary" onclick="openAcePricingCatalog(' + r.id + ')">ACE价格</button>';
            buttons += '<button class="small secondary" onclick="openAceDataWorkbench(' + r.id + ')">接口工作台</button>';
          }
          if (isMoacodeProviderCode(r.providerCode)) {
            buttons += '<button class="small secondary" onclick="openMoacodePricing(' + r.id + ')">价格</button>';
            buttons += '<button class="small secondary" onclick="openMoacodeUsage(' + r.id + ')">消耗</button>';
          }
          buttons += '<button class="small danger" onclick="deleteAiPlatform(' + r.id + ')">删除</button>';
          return '<div class="actions">' + buttons + '</div>';
        } }
      ], platforms) +
      '<div style="height:12px"></div>' +
      panel('APP 可用平台', (currentApp ? '<div class="toolbar">' +
        '<button class="secondary" type="button" onclick="openAppAiProviderSetting()">添加平台</button>' +
        '<button class="secondary" type="button" onclick="openAiFeatureLabels()">功能名称</button>' +
        '<button class="secondary" type="button" onclick="openAiTypeDefaults()">各类型默认平台</button>' +
      '</div>' : '') + '<div id="appAiSettings"></div>') + '</div>';
    renderAppAiSettings(currentApp, platforms);
    loadAiPlatformBalances(platforms);
  });
}

function aiUsagePoints(value) {
  var number = Number(value);
  return Number.isFinite(number) ? number.toLocaleString('zh-CN', { maximumFractionDigits: 6 }) : '-';
}

function renderAiUsage(page) {
  var target = $('aiConfigs'); if (!target) return;
  var request = String(Date.now()) + Math.random(); target.dataset.usageRequest = request;
  var filter = Object.assign({ query: '', platformId: '' }, state.aiUsageFilter, { appId: state.appScope });
  state.showAiUsage = true;
  page = Math.max(0, Number(page) || 0);
  setPage('aiUsage', page);
  var url = '/admin/api/ai-usage?page=' + page + '&size=20';
  ['query', 'appId', 'platformId'].forEach(function (key) { if (filter[key]) url += '&' + key + '=' + encodeURIComponent(filter[key]); });
  return Promise.all([api(url), api('/admin/api/ai-platforms')]).then(function (results) {
    if (!target.isConnected || target.dataset.usageRequest !== request) return;
    var data = results[0], platforms = results[1] || [];
    target.innerHTML = panelTitleActions('AI 使用记录', '<button class="secondary" type="button" onclick="renderAiPlatforms()">返回平台</button>') +
      '<div class="toolbar ai-usage-toolbar"><input id="aiUsageQuery" aria-label="搜索 AI 使用记录" placeholder="用户 / 手机号 / 模型 / 请求 ID" value="' + escapeAttr(filter.query) + '">' +
      select('aiUsagePlatformFilter', '平台', [{ value: '', label: '全部平台' }].concat(platforms.map(function (p) { return { value: String(p.id), label: p.displayName }; })), filter.platformId) +
      '<button type="button" onclick="searchAiUsage()">查询</button></div>' +
      '<div class="ai-usage-summary">共 ' + Number(data.totalElements || 0) + ' 条 · 消耗 ' + aiUsagePoints(data.totalPoints) + ' 点</div>' +
      table([
        { title: '时间', render: function (r) { return formatValue(r.createdAt); } },
        { title: '用户', render: function (r) { return escapeHtml(r.userName || '已删除用户') + (r.mobile && r.mobile !== r.userName ? '<div class="muted">' + escapeHtml(r.mobile) + '</div>' : ''); } },
        { title: 'APP', render: function (r) { return escapeHtml(r.appName || r.appId || '-'); } },
        { title: '平台', render: function (r) {
          var platformName = String(r.platformName || '已删除平台').trim();
          var providerName = r.providerCode ? String(aiProviderName(r.providerCode)).trim() : '';
          return escapeHtml(platformName) + (providerName && providerName.toLowerCase() !== platformName.toLowerCase()
            ? '<div class="muted">' + escapeHtml(providerName) + '</div>' : '');
        } },
        { title: '模型', render: function (r) { return escapeHtml(r.model || '-'); } },
        { title: '功能', render: function (r) { return escapeHtml(r.featureName || r.operation || '-'); } },
        { title: '消耗点数', render: function (r) { return aiUsagePoints(r.pointsCharged); } },
        { title: '操作', render: function (r) { return '<button type="button" class="small secondary" onclick="openAiUsageDetail(' + Number(r.id) + ')">详情</button>'; } }
      ], data.content || []) +
      '<div class="pager"><button class="secondary" type="button" ' + (page <= 0 ? 'disabled' : '') + ' onclick="renderAiUsage(' + (page - 1) + ')">上一页</button>' +
      '<span>' + (data.totalPages ? page + 1 : 0) + ' / ' + Number(data.totalPages || 0) + '</span>' +
      '<button class="secondary" type="button" ' + (page + 1 >= data.totalPages ? 'disabled' : '') + ' onclick="renderAiUsage(' + (page + 1) + ')">下一页</button></div>';
    $('aiUsageQuery').addEventListener('keydown', function (event) { if (event.key === 'Enter') searchAiUsage(); });
    $('aiUsagePlatformFilter').addEventListener('change', searchAiUsage);
  }).catch(function (error) { if (target.isConnected && target.dataset.usageRequest === request) toast(error.message); });
}

function searchAiUsage() {
  state.aiUsageFilter = { query: $('aiUsageQuery').value.trim(), platformId: $('aiUsagePlatformFilter').value };
  return renderAiUsage(0);
}

function openAiUsageDetail(id) {
  api('/admin/api/ai-usage/' + id).then(function (r) {
    var usage = r.usage || {}, billing = r.billing || {};
    var inputDetails = usage.input_tokens_details || usage.prompt_tokens_details || {};
    var outputDetails = usage.output_tokens_details || usage.completion_tokens_details || {};
    var input = firstPresent(usage.prompt_tokens, usage.input_tokens, billing.inputTokens);
    var output = firstPresent(usage.completion_tokens, usage.output_tokens, billing.outputTokens);
    var hit = firstPresent(inputDetails.cached_tokens, usage.prompt_cache_hit_tokens, usage.cache_read_input_tokens);
    var written = firstPresent(usage.cache_creation_input_tokens, inputDetails.cache_write_tokens);
    var miss = usage.prompt_cache_miss_tokens;
    if (miss == null && Number.isFinite(input) && Number.isFinite(hit) && hit <= input) miss = input - hit;
    var total = firstPresent(usage.total_tokens,
      Number.isFinite(input) && Number.isFinite(output) ? input + output : null);
    var body = detailList({ '用户': r.userName || r.mobile, 'APP': r.appName || r.appId, '平台': r.platformName,
      '供应商': aiProviderName(r.providerCode), '模型': r.model, '功能': r.featureName || r.operation,
      '功能路径': r.feature,
      '时间': r.createdAt, '请求 ID': r.requestId, '上游请求 ID': r.providerRequestId,
      '消耗点数': aiUsagePoints(r.pointsCharged), '扣费后余额': aiUsagePoints(r.balanceAfter) }) +
      sectionBlock('用量与计费', detailList({ '输入 Token': input, '输出 Token': output, '总 Token': total,
        '推理 Token': outputDetails.reasoning_tokens,
        '缓存命中 Token': hit, '缓存未命中 Token': miss, '缓存写入 Token': written,
        '缓存命中率': Number.isFinite(hit) && input > 0 && hit <= input ? (hit / input).toLocaleString('zh-CN', {style: 'percent', maximumFractionDigits: 2}) : null,
        '原币成本': billing.costAmount, '币种': billing.costCurrency, 'ACE 点数（P）': firstPresent(billing.aceCredits, r.aceCredits),
        '点数折算': billing.currencyToPoints, '倍率': firstPresent(billing.billingMultiplier, billing.multiplier, r.multiplier) }));
    if (billing.priceSnapshot) body += '<details><summary>价格快照</summary><pre>' + escapeHtml(JSON.stringify(billing.priceSnapshot, null, 2)) + '</pre></details>';
    openModal('AI 使用详情', body, '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (error) { toast(error.message); });
}

function openAiTypeDefaults() {
  var appId = state.appScope;
  if (!appId) { toast('请选择 APP'); return; }
  var query = '?appId=' + encodeURIComponent(appId);
  var url = '/admin/api/app-ai-providers/type-defaults' + query;
  Promise.all([api(url), api('/admin/api/app-ai-providers' + query), api('/admin/api/ai-platforms')]).then(function (data) {
    var defaults = data[0];
    var ids = new Set(data[1].filter(function (setting) { return setting.enabled; })
      .map(function (setting) { return String(setting.aiProviderConfigId); }));
    var options = data[2].filter(function (p) { return p.enabled && ids.has(String(p.id)); })
      .map(function (p) { return { value: String(p.id), label: p.displayName }; });
    var types = { chat: '文本', embedding: '向量', image: '图片', video: '视频',
      audio: '音频', speech: '语音', music: '音乐', search: '搜索', '3d': '3D' };
    var fields = Object.keys(types).map(function (type) {
      var value = defaults[type] == null ? '' : String(defaults[type].platformId);
      var choices = [{value: '', label: type === 'speech' || type === 'music' ? '继承音频默认' : '继承 APP 默认'}].concat(options);
      if (value && !options.some(function (option) { return option.value === value; }))
        choices.push({value: value, label: '原平台已停用，请重新选择'});
      return select('aiDefaultType-' + type, types[type] + '平台', choices, value) +
        select('aiDefaultModel-' + type, types[type] + '模型', [{value: '', label: '未设置'}], '');
    });
    openModal('各类型默认平台与模型', '<div class="form-grid">' + fields.join('') + '</div>',
      '<button id="saveAiTypeDefaults" type="button">保存</button>');
    var save = $('saveAiTypeDefaults');
    var pending = new Map();
    var failed = new Set();
    function loadModels(type, current) {
      var platform = $('aiDefaultType-' + type);
      var model = $('aiDefaultModel-' + type);
      var selected = platform.value;
      var request = {};
      pending.delete(type);
      model.replaceChildren(new Option(selected ? '加载中…' : '未设置', ''));
      model.disabled = true;
      failed.delete(type);
      if (!selected) { save.disabled = pending.size > 0 || failed.size > 0; return; }
      pending.set(type, request);
      save.disabled = true;
      api('/api/ai/models' + query + '&platformId=' + encodeURIComponent(selected) + '&type=' + type)
        .then(function (result) {
          if (!model.isConnected || pending.get(type) !== request) return;
          model.replaceChildren(new Option(type === 'embedding' ? '请选择默认向量模型' : '未设置', ''));
          var models = Array.isArray(result) ? result : result.data;
          (models || []).forEach(function (item) {
            if (item.pricing && item.pricing.available) model.add(new Option(item.id, item.id));
          });
          if (current && !Array.from(model.options).some(function (option) { return option.value === current; }))
            model.add(new Option(current + '（当前不可用）', current));
          model.value = current || '';
          model.disabled = false;
        }).catch(function (err) {
          if (model.isConnected && pending.get(type) === request) {
            model.replaceChildren(new Option('模型加载失败', ''));
            failed.add(type);
            toast(err.message);
          }
        }).finally(function () {
          if (pending.get(type) !== request) return;
          pending.delete(type);
          save.disabled = pending.size > 0 || failed.size > 0;
        });
    }
    Object.keys(types).forEach(function (type) {
      var platform = $('aiDefaultType-' + type);
      platform.onchange = function () { loadModels(type); };
      loadModels(type, defaults[type] && defaults[type].model);
    });
    $('saveAiTypeDefaults').onclick = function () {
      var button = this;
      var values = {};
      Object.keys(types).forEach(function (type) {
        var value = $('aiDefaultType-' + type).value;
        if (value) values[type] = {platformId: Number(value), model: $('aiDefaultModel-' + type).value || null};
      });
      if (values.embedding && !values.embedding.model) {
        $('aiDefaultModel-embedding').focus();
        toast('请选择默认向量模型');
        return;
      }
      button.disabled = true;
      api(url, {method: 'PUT', body: values}).then(function () {
        closeModal();
        toast('默认平台与模型已保存');
      }).catch(function (err) { toast(err.message); }).finally(function () { button.disabled = false; });
    };
  }).catch(function (err) { toast(err.message); });
}

function openAiFeatureLabels() {
  var appId = state.appScope;
  if (!appId) { toast('请选择 APP'); return; }
  var url = '/admin/api/ai-usage/feature-labels?appId=' + encodeURIComponent(appId);
  api(url).then(function (labels) {
    openModal('功能名称', '<div id="aiFeatureLabelRows"></div>' +
      '<button id="addAiFeatureLabel" type="button" class="small secondary">添加</button>',
      '<button id="saveAiFeatureLabels" type="button">保存</button>');
    function addRow(key, value) {
      var row = document.createElement('div');
      row.className = 'toolbar';
      var field = document.createElement('input');
      field.placeholder = '功能路径';
      field.setAttribute('aria-label', '功能路径');
      field.value = key;
      var label = document.createElement('input');
      label.placeholder = '显示名称';
      label.setAttribute('aria-label', '显示名称');
      label.value = value;
      var remove = document.createElement('button');
      remove.type = 'button';
      remove.className = 'small secondary';
      remove.textContent = '删除';
      remove.onclick = function () { row.remove(); };
      row.append(field, label, remove);
      $('aiFeatureLabelRows').append(row);
    }
    Object.keys(labels).forEach(function (key) { addRow(key, labels[key]); });
    if (!Object.keys(labels).length) addRow('', '');
    $('addAiFeatureLabel').onclick = function () { addRow('', ''); };
    $('saveAiFeatureLabels').onclick = function () {
      var values = Object.create(null);
      var rows = $('aiFeatureLabelRows').children;
      for (var i = 0; i < rows.length; i++) {
        var fields = rows[i].querySelectorAll('input');
        var key = fields[0].value.trim();
        var label = fields[1].value.trim();
        if (!key && !label) continue;
        if (!key || !label || Object.hasOwn(values, key)) {
          toast('请填写路径和名称，每个路径只能配置一次');
          return;
        }
        values[key] = label;
      }
      api(url, { method: 'PUT', body: values }).then(function () {
        closeModal();
        toast('功能名称已保存');
      }).catch(function (err) { toast(err.message); });
    };
  }).catch(function (err) { toast(err.message); });
}

function renderAppAiSettings(appId, platforms) {
  var target = $('appAiSettings');
  if (!target) return;
  if (!appId) { target.innerHTML = '<div class="empty-cell">请在右上角选择 APP</div>'; return; }
  api('/admin/api/app-ai-providers?appId=' + encodeURIComponent(appId)).then(function (settings) {
    if (!target.isConnected || state.appScope !== appId) return;
    var byId = {};
    (platforms || []).forEach(function (platform) { byId[platform.id] = platform; });
    target.innerHTML = table([
      { title: '平台', render: function (setting) {
        var platform = byId[setting.aiProviderConfigId];
        return escapeHtml(platform ? platform.displayName : aiProviderName(setting.providerCode));
      } },
      { title: '状态', render: function (setting) { return badge(setting.enabled ? 'ENABLED' : 'DISABLED'); } },
      { title: '默认', render: function (setting) { return setting.defaultProvider ? '是' : '-'; } },
      { title: '默认模型', render: function (setting) { return escapeHtml(setting.defaultModel || parseJsonObject((byId[setting.aiProviderConfigId] || {}).configJson || '{}').defaultModel || '-'); } },
      { title: '操作', render: function (setting) {
        return setting.aiProviderConfigId ? '<button class="small" type="button" onclick="openAppAiProviderSetting(' + Number(setting.aiProviderConfigId) + ')">编辑</button>' : '-';
      } }
    ], settings || []);
  }).catch(function (err) { if (target) target.textContent = err.message; });
}

function aiProviderName(providerCode) {
  var defaults = aiPlatformDefaults[String(providerCode || '').toLowerCase()];
  return defaults ? defaults.displayName : labelOf(providerCode || '');
}

function loadAiPlatformBalances(platforms) {
  (platforms || []).forEach(function (item) {
    loadAiPlatformBalance(item, $("aiBalance" + item.id));
  });
}

function loadAiPlatformBalance(item, target) {
  if (!target) return;
  if (!aiProviderSupportsBalance(item.providerCode)) {
    target.textContent = "-";
    return;
  }
  if (item.providerCode === "acedata") {
    if (typeof item.balanceTokenConfigured !== "boolean") {
      target.textContent = "后端版本未更新";
      return;
    }
    if (!parseJsonObject(item.configJson || "{}").balanceApplicationId || !item.balanceTokenConfigured) {
      target.textContent = "未配置";
      return;
    }
  }
  target.textContent = "查询中";
  return api('/admin/api/ai-platforms/' + item.id + '/account-balance').then(function (data) {
    if (target.isConnected) target.innerHTML = aiBalanceHtml(data, item.providerCode);
  }).catch(function (err) {
    if (!target.isConnected) return;
    var message = err.message || "查询失败";
    target.innerHTML = '<span class="muted" title="' + escapeAttr(message) + '">查询失败</span>';
  });
}

function aiProviderSupportsBalance(providerCode) {
  var code = String(providerCode || "").toLowerCase();
  return code === "deepseek" || code === "moacode" || code === "acedata";
}

function aiBalanceHtml(data, providerCode) {
  data = data || {};
  var code = String(providerCode || data.providerCode || "").toLowerCase();
  var balance = data.balanceSummary || {};
  var usage = data.usageSummary || {};
  var available = firstPresent(data.availableBalance, balance.effectiveAvailableBalance, balance.totalBalance, balance.balance, balance.subscriptionBalance, balance.payAsYouGoBalance);
  var titleParts = [];
  if (code === "acedata") {
    var quotaUnit = data.currencyUnit || "";
    var unit = /^credits?$/i.test(quotaUnit) ? " P" : (quotaUnit ? " " + quotaUnit : "");
    var expiry = Date.parse(balance.expiresAt);
    var state = balance.disabled ? "已停用" : (expiry <= Date.now() ? "已过期" : "");
    if (available !== null) titleParts.push("余额 " + available + unit);
    if (balance.usedAmount != null) titleParts.push("已用 " + balance.usedAmount + unit);
    if (balance.serviceName) titleParts.push(balance.serviceName);
    if (balance.expiresAt) titleParts.push("到期 " + balance.expiresAt);
    if (balance.allowOverdraft) titleParts.push("允许透支");
    var amount = available === null ? "无额度数值" : formatAceBalance(available) + unit;
    var detail = balance.usedAmount == null ? "" : "已用 " + formatAceBalance(balance.usedAmount) + unit;
    if (state) detail = detail ? state + " / " + detail : state;
    return '<div title="' + escapeAttr(titleParts.join("\n")) + '"><strong>' + escapeHtml(amount) + '</strong>' +
      (detail ? '<div class="muted">' + escapeHtml(detail) + '</div>' : '') + '</div>';
  }
  if (code === "deepseek") {
    titleParts.push("总余额 " + formatCurrency(available, "￥", 2));
    var deepseekDetail = [];
    (balance.balanceInfos || []).forEach(function (row) {
      titleParts.push((row.currency || row.currency_code || "CNY") + " total=" + firstPresent(row.total_balance, row.totalBalance, "-") + " granted=" + firstPresent(row.granted_balance, row.grantedBalance, "-") + " topped=" + firstPresent(row.topped_up_balance, row.toppedUpBalance, "-"));
      deepseekDetail.push((row.currency || row.currency_code || "CNY") + " " + formatCurrency(firstPresent(row.total_balance, row.totalBalance), "￥", 2));
    });
    return '<div title="' + escapeAttr(titleParts.join("\n")) + '"><strong>' + escapeHtml(formatCurrency(available, "￥", 2)) + '</strong><div class="muted">' + escapeHtml(deepseekDetail.join(" / ") || "DeepSeek") + '</div></div>';
  }
  titleParts.push("总余额 " + formatCurrency(available, "￥", 2));
  titleParts.push("订阅 " + formatCurrency(balance.subscriptionBalance, "￥", 2));
  titleParts.push("按量 " + formatCurrency(balance.payAsYouGoBalance, "￥", 2));
  titleParts.push("本月成本 " + formatCurrency(usage.totalCost, "￥", 2));
  titleParts.push("请求 " + firstPresent(usage.totalRequests, "-"));
  return '<div title="' + escapeAttr(titleParts.join("\n")) + '"><strong>' + escapeHtml(formatCurrency(available, "￥", 2)) + '</strong><div class="muted">订阅 ' + escapeHtml(formatCurrency(balance.subscriptionBalance, "￥", 2)) + ' / 按量 ' + escapeHtml(formatCurrency(balance.payAsYouGoBalance, "￥", 2)) + '</div></div>';
}

function formatAceBalance(value) {
  return Number(value).toLocaleString("zh-CN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function firstPresent() {
  for (var i = 0; i < arguments.length; i += 1) {
    var value = arguments[i];
    if (value !== null && value !== undefined && value !== "") return value;
  }
  return null;
}

function formatCurrency(value, symbol, digits) {
  if (value === null || value === undefined || value === "") return "-";
  var parsed = Number(value);
  if (!Number.isFinite(parsed)) return "-";
  return symbol + parsed.toLocaleString("zh-CN", { maximumFractionDigits: digits, minimumFractionDigits: 0 });
}

function aiModelPicker(id, label, value, optional) {
  value = value || '';
  return '<div id="' + id + 'Picker" class="field ai-model-picker" data-optional="' + (optional ? 'true' : 'false') + '">' +
    '<label for="' + id + 'Choice">' + fieldLabel(label, normalizeFieldMeta({ required: !optional })) + '</label>' +
    '<div class="ai-model-picker-controls"><select id="' + id + 'Choice" aria-label="' + escapeAttr(label) + '">' +
      '<option value="">' + (optional ? '继承平台默认模型' : '请选择模型') + '</option>' +
      (value ? '<option value="model:' + escapeAttr(value) + '" selected>' + escapeHtml(value) + '</option>' : '') +
      '<option value="manual">手动输入…</option></select><button id="' + id + 'Reload" class="secondary" type="button" title="重新读取模型目录">刷新</button></div>' +
    '<input id="' + id + '" class="hidden" aria-label="' + escapeAttr(label + '（手动输入）') + '" placeholder="输入模型 ID" value="' + escapeAttr(value) + '">' +
    '<span id="' + id + 'Status" class="muted hidden" role="status" aria-live="polite"></span></div>';
}

function renderAiModelPicker(id) {
  var root = $(id + 'Picker'), input = $(id), choice = $(id + 'Choice');
  if (!root || !input || !choice) return;
  var current = input.value, models = root.modelPickerModels || [], found = false, seen = {};
  var options = '<option value="">' + (root.dataset.optional === 'true' ? '继承平台默认模型' : '请选择模型') + '</option>';
  models.forEach(function (model) {
    var value = String(model.id || '');
    if (!value || seen[value]) return;
    seen[value] = true;
    if (value === current) found = true;
    options += '<option value="model:' + escapeAttr(value) + '">' + escapeHtml(value) + '</option>';
  });
  if (current && !found) options += '<option value="model:' + escapeAttr(current) + '">' + escapeHtml(current + '（当前值，目录未收录）') + '</option>';
  options += '<option value="manual">手动输入…</option>';
  choice.innerHTML = options;
  choice.value = root.dataset.manual === 'true' ? 'manual' : (current ? 'model:' + current : '');
  input.classList.toggle('hidden', choice.value !== 'manual');
}

function bindAiModelPicker(id, sourceUrl) {
  var root = $(id + 'Picker'), choice = $(id + 'Choice'), input = $(id), button = $(id + 'Reload'), status = $(id + 'Status');
  if (!root || root.modelPickerReload) return;
  choice.addEventListener('change', function () {
    var manual = choice.value === 'manual';
    root.dataset.manual = manual ? 'true' : 'false';
    if (!manual) input.value = choice.value.indexOf('model:') === 0 ? choice.value.slice(6) : '';
    input.classList.toggle('hidden', !manual);
    if (manual) input.focus();
  });
  root.modelPickerReload = function () {
    var url = sourceUrl();
    var serial = (root.modelPickerSerial || 0) + 1; root.modelPickerSerial = serial;
    if (root.modelPickerSource !== url) { root.modelPickerModels = []; root.modelPickerSource = url; renderAiModelPicker(id); }
    button.disabled = true; status.textContent = '读取中…'; status.classList.remove('hidden');
    return api(url).then(function (models) {
      if (!root.isConnected || serial !== root.modelPickerSerial) return;
      root.modelPickerModels = (models || []).filter(function (model) { return model.type === 'chat' || model.type === 'text'; });
      renderAiModelPicker(id);
      status.textContent = root.modelPickerModels.length ? '' : '暂无已同步模型，可手动输入';
      status.classList.toggle('hidden', !!root.modelPickerModels.length);
    }).catch(function (error) {
      if (!root.isConnected || serial !== root.modelPickerSerial) return;
      status.textContent = '模型读取失败，已保留当前值'; status.title = error.message; status.classList.remove('hidden');
    }).finally(function () { if (root.isConnected && serial === root.modelPickerSerial) button.disabled = false; });
  };
  button.addEventListener('click', root.modelPickerReload);
  root.modelPickerReload();
}

function bindAiPlatformModelPicker(item) {
  var mode = $('aiUpstreamMode');
  if (mode) mode.addEventListener('change', function () {
    $('aiMoacodePaths').hidden = mode.value !== 'manual';
  });
  bindAiModelPicker('aiDefaultModel', function () {
    return item.id ? '/admin/api/ai-platforms/' + item.id + '/models?type=chat'
      : '/admin/api/ai-platforms/models?providerCode=' + encodeURIComponent(item.providerCode || 'acedata') + '&type=chat';
  });
}

function moacodeUpstreamFields(config) {
  var legacyChat = config.apiType === 'chat_completions';
  var mode = config.upstreamMode || (legacyChat ? 'manual' : 'auto');
  var paths = config.upstreamPaths || {};
  return select('aiUpstreamMode', '上游 API', [
    { value: 'auto', label: '自动' }, { value: 'manual', label: '手动' }
  ], mode) + '<div id="aiMoacodePaths" style="grid-column:1/-1"' + (mode === 'manual' ? '' : ' hidden') +
    '><div class="ai-config-section-grid">' +
    input('aiGptPath', 'GPT 路径', paths.gpt || (legacyChat ? '/v1/chat/completions' : '/v1/responses'), { required: false }) +
    input('aiClaudePath', 'Claude 路径', paths.claude || '/v1/messages', { required: false }) +
    input('aiGeminiPath', 'Gemini 路径', paths.gemini || '/v1beta/models/{model}:generateContent', { required: false }) +
    '</div></div>';
}

function aiPlatformForm(item) {
  item = item || {};
  var config = parseJsonObject(item.configJson || '{}');
  var isCreate = !item.id;
  var defaultCode = item.providerCode || 'acedata';
  var defaults = aiPlatformDefaults[defaultCode] || aiPlatformDefaults.acedata;
  var isMoacode = isMoacodeProviderCode(defaultCode);
  var managedModels = defaultCode === 'moacode' || defaultCode === 'deepseek';
  var modelPoints = config.modelPointPricing || {};
  var pricing = config.tokenPricing || {};
  var acePricing = config.acePointPricing || {};
  var defaultPricing = (pricing.models && pricing.models.default) || {};
  var sections = [];
  sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>基本信息</strong><span>后台识别和用户侧展示</span></div><div class="ai-config-section-grid">' +
    (isCreate ? select('aiProviderCode', '支持的平台', Object.keys(aiPlatformDefaults).map(function (code) { return { value: code, label: aiProviderName(code) }; }), defaultCode) : '<input id="aiProviderCode" type="hidden" value="' + escapeAttr(defaultCode) + '"><div class="field"><span>AI平台</span><strong>' + escapeHtml(aiProviderName(defaultCode)) + '</strong></div>') +
    input('aiProviderName', '名称', item.displayName || defaults.displayName) +
    input('aiPublicSortOrder', '排序', config.publicSortOrder || 100, { required: false, type: 'number' }) +
    checkbox('aiPublicHidden', '用户侧隐藏', !!config.publicHidden) +
    input('aiPublicId', '用户侧公开 ID', config.publicId || defaults.publicId || '') +
    input('aiPublicName', '用户侧显示名', config.publicName || defaults.publicName || '') +
    input('aiPublicFamily', '用户侧分组名', config.publicFamily || defaults.publicFamily || '') +
    aiModelPicker('aiDefaultModel', '默认模型', config.defaultModel || defaults.defaultModel || '', false) + '</div></section>');
  var isAce = defaultCode === 'acedata';
  var baseUrlField = defaults.docs
    ? inputWithLink('aiModelBaseUrl', 'AI 调用 Base URL', item.baseUrl || defaults.baseUrl, defaults.docs, '打开官方接口文档', { required: !isAce, hint: isAce ? '固定为官方地址' : '' })
    : input('aiModelBaseUrl', 'AI 调用 Base URL', item.baseUrl || '');
  var apiKeyLabel = {
    acedata: 'ACE Data API Key', api2d: 'API2D 主账号模型 API Key',
    deepseek: 'DeepSeek API Key', moacode: 'MoaCode API Key'
  }[defaultCode] || 'API Key';
  var apiKeyMeta = {
    required: isCreate, type: 'password',
    hint: item.apiKeyPreview ? item.apiKeyPreview + ' · 留空保留现有 API Key' : (isCreate ? '' : '未配置')
  };
  var keyField = defaults.keyUrl
    ? inputWithLink('aiSharedApiKey', apiKeyLabel, '', defaults.keyUrl, '打开 API Key 管理页', apiKeyMeta)
    : input('aiSharedApiKey', apiKeyLabel, '', apiKeyMeta);
  sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>连接设置</strong></div><div class="ai-config-section-grid">' +
    baseUrlField + keyField +
    (isMoacode ? inputWithLink('aiConsoleBaseUrl', '余额/用量 Base URL', item.consoleBaseUrl || defaults.consoleBaseUrl, defaults.accountUrl, '打开 MoaCode 控制台', { required: false }) +
      inputWithLink('aiUsageCookie', 'MoaCode Cookie', '', defaults.accountUrl, '打开 MoaCode 控制台', { required: false, type: 'password', hint: item.usageCookieConfigured ? '******** · 留空保留现有 Cookie' : '' }) +
      moacodeUpstreamFields(config) : '') + '</div></section>');
  if (isAce) {
    sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>余额查询</strong>' +
      fieldIconLink('https://platform.acedata.cloud/documents/application-remaining-amount', '打开 ACE 余额查询文档') +
      '</div><div class="ai-config-section-grid">' +
      inputWithLink('aiAceApplicationId', 'ACE Application ID', config.balanceApplicationId || '', defaults.applicationsUrl, '打开 ACE 应用列表', { required: false, hint: '填写要查询额度的 ACE 应用 ID' }) +
      inputWithLink('aiAcePlatformToken', 'ACE 账户令牌', '', defaults.platformTokensUrl, '打开 ACE 账户令牌管理页', { required: false, type: 'password', hint: item.balanceTokenConfigured ? '******** · 留空保留现有令牌' : '在 ACE 控制台创建账户令牌' }) +
      '</div></section>');
  }
  if (defaultCode === 'acedata') sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>点数倍率</strong></div><div class="ai-config-section-grid">' + input('aiAceCreditMultiplier', '每 1 P 折算用户点数', acePricing.creditToPoints || '1.5', { required: false, type: 'number', hint: '用户扣点 = ACE 点数 × 倍率' }) + '<div class="ai-config-note">模型价格按 ACE 官方目录同步，聊天、图片、视频、语音等沿用各自的计量单位。</div></div></section>');
  else if (managedModels) {
    // The MoaCode label follows its console. Billing still uses the numeric CNY rates.
    var currencyToPointsLabel = defaultCode === 'moacode' ? '每美元折算点数' : '每元折算点数';
    sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>点数折算</strong></div><div class="ai-config-section-grid">' + input('aiCurrencyToPoints', currencyToPointsLabel, modelPoints.currencyToPoints || 100, { type: 'number', hint: '按模型价格 × 点数折算 × 倍率计费' }) + input('aiModelBillingMultiplier', '点数倍率', modelPoints.billingMultiplier || 1.5, { type: 'number' }) + '</div></section>');
  }
  else sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>内部点数计费</strong><span>按上游模型 token 用量记入用户流水</span></div><div class="ai-config-section-grid">' + input('aiPointValueCny', '每点折合人民币', pricing.pointValueCny || '0.01', { required: false, type: 'number' }) + input('aiBillingMultiplier', '点数倍率', pricing.billingMultiplier || '1.5', { required: false, type: 'number' }) + input('aiPromptPrice', '输入价/百万 token（元）', defaultPricing.prompt || '1', { required: false, type: 'number' }) + input('aiCompletionPrice', '输出价/百万 token（元）', defaultPricing.completion || '2', { required: false, type: 'number' }) + input('aiCacheHitPrice', '缓存读价/百万 token（元）', defaultPricing.cacheHit || '0.1', { required: false, type: 'number' }) + input('aiCacheMissPrice', '缓存写价/百万 token（元）', defaultPricing.cacheMiss || '1', { required: false, type: 'number' }) + '</div></section>');
  if (defaultCode === 'compatible') sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>向量模型</strong></div><div class="ai-config-section-grid">' + input('aiEmbeddingModels', '模型 ID（逗号分隔）', (config.embeddingModels || []).join(', '), { required: false }) + '</div></section>');
  sections.push('<section class="ai-config-section"><div class="ai-config-section-head"><strong>能力与文档</strong><span>接口能力由平台适配器维护</span></div><div class="ai-config-section-grid">' + input('aiDocsUrl', '文档地址', config.docs || defaults.docs || '', { required: false }) + '<div class="ai-config-note">支持聊天、流式、图片、视频、音频等能力会按平台适配器生效。</div></div></section>');
  return '<div id="aiPlatformFormRoot" class="ai-platform-form" data-config="' + escapeAttr(JSON.stringify(config)) + '">' + sections.join('') + '</div>';
}

function aiPlatformBody() {
  var providerField = $('aiProviderCode');
  if (!providerField) throw new Error("AI 平台类型未选择");
  var provider = providerField.value;
  var sharedApiKey = $('aiSharedApiKey').value.trim();
  var credentials = {};
  if (sharedApiKey) credentials.apiKey = sharedApiKey;
  if (provider === 'acedata') {
    var aceToken = $('aiAcePlatformToken').value.trim();
    var aceApplicationId = $('aiAceApplicationId').value.trim();
    if (!aceApplicationId) credentials.platformToken = null;
    else if (aceToken) credentials.platformToken = aceToken;
  } else {
    if (sharedApiKey) {
      credentials.adminApiKey = sharedApiKey;
      credentials.modelApiKey = sharedApiKey;
    }
    var usageCookieField = $('aiUsageCookie');
    if (usageCookieField && usageCookieField.value.trim()) credentials.usageCookie = usageCookieField.value.trim();
  }
  return {
    providerCode: provider,
    displayName: $('aiProviderName').value,
    baseUrl: $('aiModelBaseUrl').value,
    consoleBaseUrl: $('aiConsoleBaseUrl') ? $('aiConsoleBaseUrl').value : null,
    configJson: aiPlatformConfigJson(),
    credentialJson: Object.keys(credentials).length ? JSON.stringify(credentials) : null
  };
}

function bindAiPlatformDefault(mode) {
  bindAiPlatformModelPicker({ providerCode: $('aiProviderCode') && $('aiProviderCode').value });
  var provider = $("aiProviderCode");
  if (!provider) return;
  provider.addEventListener("change", function () {
    if (mode === "create") {
      var selectedCode = provider.value;
      api('/admin/api/ai-platforms').then(function (platforms) {
        var defaults = aiPlatformDefaults[selectedCode] || {};
        var sameTypeCount = (platforms || []).filter(function (item) { return item.providerCode === selectedCode; }).length;
        var baseName = defaults.displayName || labelOf(selectedCode);
        var displayName = sameTypeCount ? baseName + ' ' + (sameTypeCount + 1) : baseName;
        openModal('AI平台配置', aiPlatformForm({ providerCode: selectedCode, displayName: displayName }), '<button class="secondary" type="button" onclick="closeModal()">取消</button><button type="button" onclick="saveAiPlatformCreate()">保存</button>');
        bindAiPlatformDefault("create");
      }).catch(function (error) { toast(error.message); });
      return;
    }
    var d = aiPlatformDefaults[provider.value] || {};
    $("aiProviderName").value = d.displayName || labelOf(provider.value);
    $("aiModelBaseUrl").value = d.baseUrl || "";
    if ($("aiConsoleBaseUrl")) $("aiConsoleBaseUrl").value = d.consoleBaseUrl || "";
    if ($("aiPublicId")) $("aiPublicId").value = d.publicId || "";
    $("aiPublicName").value = d.publicName || "";
    $("aiPublicFamily").value = d.publicFamily || "";
    $("aiDefaultModel").value = d.defaultModel || "";
    $("aiDocsUrl").value = d.docs || "";
  });
}

function aiPlatformConfigJson() {
  var provider = $('aiProviderCode').value;
  var defaults = aiPlatformDefaults[provider] || {};
  var formRoot = $('aiPlatformFormRoot');
  var config = Object.assign({}, parseJsonObject(formRoot ? formRoot.dataset.config : '{}'), {
    publicId: $('aiPublicId').value,
    publicName: $('aiPublicName').value,
    publicFamily: $('aiPublicFamily').value,
    defaultModel: $('aiDefaultModel').value,
    publicSortOrder: $('aiPublicSortOrder').value ? Number($('aiPublicSortOrder').value) : 100,
    publicHidden: $('aiPublicHidden').checked,
    authScheme: defaults.authScheme || 'bearer',
    billingMode: defaults.billingMode || 'provider_balance',
    supportsChatCompletions: defaults.supportsChatCompletions !== false,
    supportsStreaming: !!defaults.supportsStreaming,
    supportsImages: !!defaults.supportsImages,
    supportsVideos: !!defaults.supportsVideos,
    supportsAudio: !!defaults.supportsAudio,
    docs: $('aiDocsUrl').value
  });
  if (provider === 'acedata') {
    config.balanceApplicationId = $('aiAceApplicationId').value.trim();
    config.acePointPricing = {
      creditToPoints: numberOrFallback($('aiAceCreditMultiplier') && $('aiAceCreditMultiplier').value, 1.5)
    };
    delete config.tokenPricing;
  } else if (provider === 'moacode' || provider === 'deepseek') {
    config.modelPointPricing = { currencyToPoints: Number($('aiCurrencyToPoints').value), billingMultiplier: Number($('aiModelBillingMultiplier').value) };
    if (provider === 'moacode') {
      config.upstreamMode = $('aiUpstreamMode').value;
      if (config.upstreamMode === 'manual') {
        config.upstreamPaths = {
          gpt: $('aiGptPath').value.trim(),
          claude: $('aiClaudePath').value.trim(),
          gemini: $('aiGeminiPath').value.trim()
        };
      }
    }
    config.supportsStreaming = false;
    delete config.tokenPricing;
  } else {
    if (provider === 'compatible') config.embeddingModels = ($('aiEmbeddingModels').value || '').split(',').map(function (value) { return value.trim(); }).filter(Boolean);
    var modelPricing = {
      prompt: numberOrFallback($('aiPromptPrice') && $('aiPromptPrice').value, 1),
      completion: numberOrFallback($('aiCompletionPrice') && $('aiCompletionPrice').value, 2),
      cacheHit: numberOrFallback($('aiCacheHitPrice') && $('aiCacheHitPrice').value, 0.1),
      cacheMiss: numberOrFallback($('aiCacheMissPrice') && $('aiCacheMissPrice').value, 1)
    };
    config.tokenPricing = {
      unit: 'point',
      costUnit: 'CNY',
      perTokens: 1000000,
      pointValueCny: numberOrFallback($('aiPointValueCny') && $('aiPointValueCny').value, 0.01),
      billingMultiplier: numberOrFallback($('aiBillingMultiplier') && $('aiBillingMultiplier').value, 1.5),
      models: {
        default: modelPricing
      }
    };
    if (provider === 'deepseek') {
      config.tokenPricing.models['deepseek-chat'] = modelPricing;
      config.tokenPricing.models['deepseek-reasoner'] = modelPricing;
    }
  }
  return JSON.stringify(config);
}

function isMoacodeProviderCode(providerCode) {
  var code = String(providerCode || "").toLowerCase();
  return code === "moacode";
}

function numberOrFallback(value, fallback) {
  var parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
}

function openAiPlatformCreate() {
  openModal('AI平台配置', aiPlatformForm({}), '<button class="secondary" type="button" onclick="closeModal()">取消</button><button type="button" onclick="saveAiPlatformCreate()">保存</button>');
  bindAiPlatformDefault("create");
}

function saveAiPlatformCreate() {
  api('/admin/api/ai-platforms', { method: 'POST', body: aiPlatformBody() }).then(aiPlatformSaved).catch(function (err) { toast(err.message); });
}

function aiPlatformSaved(item) {
  closeModal(); renderAiPlatforms();
  if (item.providerCode !== 'moacode' && item.providerCode !== 'deepseek') return;
  toast('已保存，正在同步模型价格');
  api('/admin/api/ai-platforms/' + item.id + '/model-catalog/refresh', { method: 'POST' }).then(function (data) {
    toast(data.lastError ? '已保存；模型同步失败，可在平台详情中查看' : '模型价格已同步');
  }).catch(function (err) { toast('已保存；' + err.message); });
}

function openAiPlatformDetail(id) {
  api('/admin/api/ai-platforms/' + id).then(function (item) {
    var config = parseJsonObject(item.configJson || '{}');
    var body = detailList({
      '名称': item.displayName,
      '默认模型': config.defaultModel,
      '模型 Base URL': item.baseUrl,
      '后台 Base URL': item.consoleBaseUrl,
      '计费模式': config.billingMode,
      '状态': item.enabled ? '启用' : '停用'
    }) + sectionBlock('模型价格', '<div id="aiPlatformPricingBlock">加载中</div>');
    var footer = '<button class="secondary" type="button" onclick="openAiPlatformEdit(' + id + ')">编辑</button>';
    if (item.providerCode === 'acedata') footer += '<button type="button" onclick="openAceDataWorkbench(' + id + ')">接口工作台</button>';
    if (isMoacodeProviderCode(item.providerCode)) {
      footer += '<button class="secondary" type="button" onclick="openMoacodeUsage(' + id + ')">消耗</button>';
    }
    footer += '<button class="secondary" type="button" onclick="closeModal()">关闭</button>';
    openModal('AI平台详情', body, footer);
    loadAiPlatformPricingIntoDetail(item);
  }).catch(function (err) { toast(err.message); });
}

function loadAiPlatformPricingIntoDetail(item) {
  var block = $("aiPlatformPricingBlock");
  if (!block) return;
  if (item.providerCode === 'acedata') {
    loadAcePricingIntoDetail(block, item.id);
    return;
  }
  if (item.providerCode === 'moacode' || item.providerCode === 'deepseek') {
    api('/admin/api/ai-platforms/' + item.id + '/model-catalog').then(function (data) {
      if (block.isConnected) block.innerHTML = providerModelCatalogHtml(item.id, data);
    }).catch(function (err) {
      if (block.isConnected) block.innerHTML = '<div class="empty-cell">' + escapeHtml(err.message || '价格读取失败') + '</div>';
    });
    return;
  }
  var config = parseJsonObject(item.configJson || '{}');
  var pricing = config.tokenPricing || config.pricing || {};
  var models = pricing.models || {};
  var rows = Object.keys(models).map(function (model) {
    var row = models[model] || {};
    return {
      model: model,
      prompt: row.prompt,
      completion: row.completion,
      cacheHit: row.cacheHit,
      cacheMiss: row.cacheMiss,
      requestCost: row.requestCost
    };
  });
  if (!rows.length && config.defaultModel) {
    rows = [{ model: config.defaultModel, prompt: '-', completion: '-', cacheHit: '-', cacheMiss: '-', requestCost: '-' }];
  }
  block.innerHTML = (pricing.unit || pricing.costUnit || pricing.billingMultiplier || pricing.pointValueCny
    ? detailList({
      '单位': pricing.unit,
      '成本币种': pricing.costUnit,
      '每单位 tokens': pricing.perTokens,
      '1P折合': pricing.pointValueCny,
      '计费倍率': pricing.billingMultiplier
    }) : '') + compactTable([
      { title: '模型', key: 'model' },
      { title: '输入', key: 'prompt' },
      { title: '输出', key: 'completion' },
      { title: '缓存读', key: 'cacheHit' },
      { title: '缓存写', key: 'cacheMiss' },
      { title: '请求', key: 'requestCost' }
    ], rows);
}

function openAiPlatformEdit(id) {
  api('/admin/api/ai-platforms/' + id).then(function (item) {
    var footer = '';
    if (isMoacodeProviderCode(item.providerCode)) {
      footer += '<button class="secondary" type="button" onclick="openMoacodePricing(' + id + ')">价格</button>';
      footer += '<button class="secondary" type="button" onclick="openMoacodeUsage(' + id + ')">消耗</button>';
    }
    footer += '<button class="danger" type="button" onclick="deleteAiPlatform(' + id + ')">删除</button>' +
      '<button class="secondary" type="button" onclick="closeModal()">取消</button>' +
      '<button type="button" onclick="saveAiPlatformEdit(' + id + ')">保存</button>';
    openModal('编辑AI平台', aiPlatformForm(item), footer);
    bindAiPlatformModelPicker(item);
    var code = $('aiProviderCode'); if (code) code.disabled = true;
  }).catch(function (err) { toast(err.message); });
}

function saveAiPlatformEdit(id) {
  api('/admin/api/ai-platforms/' + id, { method: 'PUT', body: Object.assign({ mergeCredentials: true }, aiPlatformBody()) })
    .then(aiPlatformSaved).catch(function (err) { toast(err.message); });
}

function toggleAiPlatform(id, enabled) {
  api('/admin/api/ai-platforms/' + id + '/status', { method: 'PATCH', body: { enabled: !enabled } })
    .then(function () { toast('AI平台状态已更新'); renderAiPlatforms(); })
    .catch(function (err) { toast(err.message); });
}

function deleteAiPlatform(id) {
  if (!confirm('确定删除这个AI平台配置？')) return;
  api('/admin/api/ai-platforms/' + id, { method: 'DELETE' }).then(function () {
    toast('AI平台配置已删除');
    closeModal();
    renderAiPlatforms();
  }).catch(function (err) { toast(err.message); });
}

function providerModelCatalogHtml(id, data) {
  return detailList({ '最近同步': data.lastSuccessAt || '尚未同步', '同步状态': data.lastError || '正常' }) +
    '<button class="secondary" type="button" onclick="refreshProviderModelCatalog(' + id + ', this)">刷新模型价格</button>' +
    compactTable([
      { title: '模型', key: 'id' },
      { title: '币种', render: function (r) { return escapeHtml((r.rates || {}).currency || '-'); } },
      { title: '输入 / 百万', render: function (r) { return formatValue((r.rates || {}).prompt); } },
      { title: '输出 / 百万', render: function (r) { return formatValue((r.rates || {}).completion); } },
      { title: '缓存读 / 百万', render: function (r) { return formatValue((r.rates || {}).cacheHit); } },
      { title: '缓存写 / 百万', render: function (r) { return formatValue((r.rates || {}).cacheWrite); } },
      { title: '每次请求', render: function (r) { return formatValue((r.rates || {}).requestCost); } },
      { title: '计费档位', render: function (r) { return (r.rates || {}).ratePolicy === 'lowest_published' ? '<span title="存在峰谷价格时，内部点数按官方最低档折算；差额由平台承担">目录最低档</span>' : ((r.rates || {}).ratePolicy === 'account_priority' ? '账号渠道' : '标准'); } }
    ], data.models || []);
}

function refreshProviderModelCatalog(id, button) {
  button.disabled = true; button.textContent = '同步中…';
  api('/admin/api/ai-platforms/' + id + '/model-catalog/refresh', { method: 'POST' }).then(function (data) {
    var block = $('aiPlatformPricingBlock');
    if (block) block.innerHTML = providerModelCatalogHtml(id, data);
    toast(data.lastError ? (data.usingPreviousCatalog ? '同步失败，继续使用上次目录' : '同步失败，尚无可用目录') : '模型价格已同步');
  }).catch(function (err) { toast(err.message); }).finally(function () {
    if (button.isConnected) { button.disabled = false; button.textContent = '刷新模型价格'; }
  });
}

function openMoacodePricing(id) {
  api('/admin/api/ai-platforms/' + id + '/model-catalog').then(function (data) {
    openModal('模型价格', '<div id="aiPlatformPricingBlock">' + providerModelCatalogHtml(id, data) + '</div>', '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function openMoacodeUsage(id) {
  api('/admin/api/ai-platforms/' + id + '/moacode/usage').then(function (data) {
    var balance = data.balanceSummary || {};
    var usage = data.usageSummary || {};
    openModal('MoaCode 消耗',
      detailList({
        '余额': balance.balance,
        '总余额': balance.totalBalance,
        '订阅余额': balance.subscriptionBalance,
        '按量余额': balance.payAsYouGoBalance,
        '团队': balance.teamName,
        '团队日剩余额度': balance.teamDailyRemainingBalance,
        '用户日剩余额度': balance.userDailyRemainingBalance,
        '团队周消耗': balance.teamWeekSpend,
        '团队月消耗': balance.teamMonthSpend,
        '有效可用额度': balance.effectiveAvailableBalance,
        '周额度': balance.weeklyLimit,
        '周消耗': balance.weeklySpentBalance,
        '成员数': usage.memberCount,
        '请求数': usage.totalRequests,
        '输入 tokens': usage.totalInputTokens,
        '输出 tokens': usage.totalOutputTokens,
        '缓存写 tokens': usage.totalCacheCreationTokens,
        '缓存读 tokens': usage.totalCacheReadTokens,
        '总成本': usage.totalCost,
        '首次请求': usage.firstRequestAt,
        '最近请求': usage.lastRequestAt
      }) + sectionBlock('模型消耗', compactTable([
        { title: '模型', key: 'model' },
        { title: '请求数', key: 'requests' },
        { title: '输入', key: 'inputTokens' },
        { title: '输出', key: 'outputTokens' },
        { title: '缓存写', key: 'cacheCreationTokens' },
        { title: '缓存读', key: 'cacheReadTokens' },
        { title: '成本', key: 'cost' }
      ], usage.models || [])),
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
  }).catch(function (err) { toast(err.message); });
}

function openAppAiProviderSetting(selectedPlatformId) {
  Promise.all([loadApps(), api('/admin/api/ai-platforms')]).then(function (result) {
    var apps = result[0] || [];
    var platforms = result[1] || [];
    var currentApp = state.appScope;
    if (!platforms.length) { toast('请先在 AI 平台列表添加平台配置'); return; }
    var platformOptions = platforms.map(function (item) { return { value: String(item.id), label: item.displayName }; });
    openModal('APP AI 平台接入配置', '<div class="form-grid app-ai-provider-form">' +
      select('appAiAppId', 'APP', [{ value: '', label: '请选择 APP' }].concat(apps.map(function (a) { return { value: a.appId, label: a.appName + '（' + a.appId + '）' }; })), currentApp) +
      select('appAiPlatformId', 'AI 平台配置', platformOptions, String(selectedPlatformId || platforms[0].id)) +
      '<div class="field-section">接入状态</div>' + checkbox('appAiEnabled', '允许此 APP 使用该平台', true) +
      checkbox('appAiDefaultProvider', '设为此 APP 的默认平台', false) +
      aiModelPicker('appAiDefaultModel', '默认模型', '', true) +
      '</div>', '<button class="secondary" type="button" onclick="closeModal()">取消</button><button type="button" id="saveAppAiProviderSetting" onclick="saveAppAiProviderSetting()">保存</button>');
    bindAiModelPicker('appAiDefaultModel', function () { return '/admin/api/ai-platforms/' + encodeURIComponent($('appAiPlatformId').value) + '/models?type=chat'; });
    var appField = $('appAiAppId'), platformField = $('appAiPlatformId');
    function loadSettings() {
      var appId = $('appAiAppId').value;
      var platformId = $('appAiPlatformId').value;
      var saveButton = $('saveAppAiProviderSetting');
      saveButton.disabled = true;
      var activeApp = apps.find(function (app) { return app.appId === appId; });
      saveButton.textContent = activeApp ? '保存至' + activeApp.appName : '请先选择 APP';
      if (!activeApp) { $('appAiDefaultModel').value = ''; renderAiModelPicker('appAiDefaultModel'); return; }
      api('/admin/api/app-ai-providers?appId=' + encodeURIComponent(appId)).then(function (settings) {
        if (!appField.isConnected || !platformField.isConnected || appField.value !== appId || platformField.value !== platformId) return;
        var selected = (settings || []).find(function (item) { return String(item.aiProviderConfigId) === platformId; });
        var platform = platforms.find(function (item) { return String(item.id) === platformId; });
        var config = parseJsonObject(platform && platform.configJson || '{}');
        $('appAiEnabled').checked = selected ? selected.enabled : true;
        $('appAiDefaultProvider').checked = selected ? selected.defaultProvider : false;
        $('appAiDefaultModel').value = selected && selected.defaultModel || '';
        var picker = $('appAiDefaultModelPicker');
        picker.dataset.manual = 'false';
        renderAiModelPicker('appAiDefaultModel');
        picker.modelPickerReload();
        saveButton.disabled = false;
      }).catch(function (error) { if (appField.isConnected) toast(error.message); });
    }
    $('appAiAppId').addEventListener('change', loadSettings);
    $('appAiPlatformId').addEventListener('change', loadSettings);
    loadSettings();
  }).catch(function (error) { toast(error.message); });
}

function saveAppAiProviderSetting() {
  var appId = $('appAiAppId').value;
  if (!appId || $('saveAppAiProviderSetting').disabled) { toast('请先选择 APP 并等待配置读取完成'); return; }
  var button = $('saveAppAiProviderSetting'); button.disabled = true;
  api('/admin/api/app-ai-providers', { method: 'POST', body: {
    appId: $('appAiAppId').value,
    platformId: Number($('appAiPlatformId').value),
    enabled: $('appAiEnabled').checked,
    defaultProvider: $('appAiDefaultProvider').checked,
    defaultModel: $('appAiDefaultModel').value.trim(),
  }}).then(function () {
    toast('APP AI 平台配置已保存'); closeModal(); renderAiPlatforms();
  }).catch(function (err) { if (button.isConnected) button.disabled = false; toast(err.message); });
}

function renderTools() {
  var launchCurl = "curl -X POST http://localhost:8888/api/device/launch -H 'Content-Type: application/json' -d '{\"appId\":\"<appId>\",\"deviceCode\":\"<deviceCode>\",\"platform\":\"ios\",\"version\":\"1.0.0\"}'";
  var payCurl = "curl -X POST http://localhost:8888/api/payment/create-order -H 'Content-Type: application/json' -d '{\"appId\":\"<appId>\",\"deviceId\":1,\"packageId\":1,\"payChannel\":\"ALIPAY\"}'";
  $("tools").innerHTML =
    (isSuperAdmin() ? panel("配置导入 / 导出", '<div class="configuration-transfer-controls">' +
      '<button class="secondary" type="button" onclick="exportConfiguration()">导出所有配置</button>' +
      '<label>备份文件<input id="configurationFile" type="file" accept=".zip,.json,application/zip,application/json"></label>' +
      '<button type="button" onclick="previewConfigurationImport()">预览导入</button></div>') +
    '<div style="height:12px"></div>' : "") +
    panel("演示数据", '<button type="button" onclick="createDemo()">创建演示数据</button>') +
    '<div style="height:12px"></div>' +
    panel("设备码支付接入", '<div class="actions"><button type="button" onclick="copyEncodedText(\'' + encodeURIComponent(launchCurl) + '\')">复制启动上报 curl</button>' +
      '<button type="button" onclick="copyEncodedText(\'' + encodeURIComponent(payCurl) + '\')">复制支付宝下单 curl</button>' +
      '<button class="secondary" type="button" onclick="downloadOpenApi()">下载 OpenAPI</button></div>') +
    '<div style="height:12px"></div>' +
    panel("模拟支付回调", '<div class="form-grid">' +
      select("mockNotifyChannel", "渠道", [
        optionOf("ALIPAY"),
        optionOf("WECHAT"),
        optionOf("AGGREGATE")
      ], "ALIPAY") +
      input("mockNotifyOrderNo", "订单号") +
      input("mockNotifyTradeNo", "交易号", "MOCK-" + Date.now()) +
      '<button type="button" onclick="mockPaymentNotify()">提交回调</button>' +
      '</div>') +
    '<div style="height:12px"></div>' +
    panel("常用入口", '<p><a href="/swagger" target="_blank">Swagger 接口文档</a></p><p><a href="/docs" target="_blank">文档别名</a></p><p><a href="/actuator/health" target="_blank">健康检查</a></p>');
}

var configurationSectionLabels = {
  apps: "应用", aiProviders: "AI 平台", searchPlatforms: "搜索平台", notificationChannels: "通知渠道",
  paymentChannels: "支付渠道", platformPolicies: "平台策略", appAiSettings: "应用 AI 参数",
  packages: "套餐", products: "商品", plans: "商品规格", purchasePages: "购买页",
  websiteProducts: "官网产品", websiteArticles: "官网文章", websitePages: "官网页面", websiteSettings: "站点设置",
  websiteMedia: "媒体库", resourceFiles: "资源文件"
};

function exportConfiguration() {
  openRiskConfirm("导出所有配置", "配置包包含支付、通知和应用密钥，请妥善保管。", "确认导出", function () {
    closeModal();
    state.exportConfirmed = true;
    exportCsv("/admin/api/configuration-transfer/backup", "lianpayhub-backup-" + new Date().toISOString().slice(0, 10) + ".zip");
    state.exportConfirmed = false;
  }, { reasonRequired: false });
}

function configurationImportReport(result) {
  var rows = result.sections.map(function (item) {
    return '<tr><td>' + escapeHtml(configurationSectionLabels[item.section] || item.section) + '</td><td>' + item.added +
      '</td><td>' + item.identical + '</td><td>' + item.updated + '</td><td>' + item.keptLocal + '</td></tr>';
  }).join("");
  var conflicts = result.sections.filter(function (item) { return item.conflicts > 0; }).map(function (item) {
    return '<p style="overflow-wrap:anywhere">' + escapeHtml(configurationSectionLabels[item.section] || item.section) + ': ' + escapeHtml(item.conflictKeys.join(", ")) + '</p>';
  }).join("");
  return '<div class="table-wrap"><table><thead><tr><th>配置</th><th>新增</th><th>相同跳过</th><th>覆盖</th><th>保留本机</th></tr></thead><tbody>' + rows + '</tbody></table></div>' + conflicts;
}

function previewConfigurationImport() {
  var file = $("configurationFile").files[0];
  if (!file) { toast("请选择配置文件"); return; }
  var isArchive = /\.zip$/i.test(file.name);
  if (file.size > (isArchive ? 2 * 1024 * 1024 * 1024 : 20 * 1024 * 1024)) { toast("备份文件超过大小限制"); return; }
  var configuration;
  function transfer(preview, strategy) {
    if (!isArchive) return api("/admin/api/configuration-transfer/import?preview=" + preview + "&strategy=" + strategy, { method: "POST", body: configuration });
    var form = new FormData(); form.append("file", file);
    return fetch("/admin/api/configuration-transfer/restore?preview=" + preview + "&strategy=" + strategy, {
      method: "POST", headers: { Authorization: "Bearer " + state.token }, body: form
    }).then(function (response) {
      return response.json().then(function (result) {
        if (isAuthExpired(response.status, result)) handleAuthExpired(result.message || "登录已过期");
        if (!response.ok || result.code !== 0) throw new Error(result.message || "导入失败");
        return result.data;
      });
    });
  }
  setBusy(true);
  (isArchive ? Promise.resolve() : file.text().then(function (text) { configuration = JSON.parse(text); })).then(function () {
    return transfer(true, "KEEP_LOCAL");
  }).then(function (result) {
    openModal("导入预览", configurationImportReport(result) + '<label>全部冲突处理<select id="configurationStrategy"><option value="KEEP_LOCAL">保留本机配置</option><option value="OVERWRITE">使用导入配置</option></select></label>',
      '<button class="secondary" type="button" onclick="closeModal()">取消</button><button id="configurationApplyBtn" type="button">确认导入</button>');
    $("configurationStrategy").addEventListener("change", function () {
      var overwrite = this.value === "OVERWRITE";
      var rows = $("modalBody").querySelectorAll("tbody tr");
      result.sections.forEach(function (item, index) {
        if (!rows[index]) return;
        rows[index].cells[3].textContent = overwrite ? item.conflicts : 0;
        rows[index].cells[4].textContent = overwrite ? 0 : item.conflicts;
      });
    });
    $("configurationApplyBtn").addEventListener("click", function () {
      var strategy = $("configurationStrategy").value;
      $("configurationApplyBtn").disabled = true;
      transfer(false, strategy)
        .then(function (actual) {
          openModal("导入完成", configurationImportReport(actual), '<button class="secondary" type="button" onclick="closeModal()">关闭</button>');
          $("configurationFile").value = "";
        }).catch(function (err) {
          if ($("configurationApplyBtn")) $("configurationApplyBtn").disabled = false;
          toast(err.message);
        });
    });
  }).catch(function (err) { toast(err.message); }).then(function () { setBusy(false); });
}

function downloadOpenApi() {
  exportCsv("/v3/api-docs", "lianpayhub-openapi.json");
}

function createDemo() {
  api("/admin/api/demo/device-vip", { method: "POST" }).then(function (data) {
    toast(data.message);
    switchView("dashboard");
  }).catch(function (err) { toast(err.message); });
}

function mockPaymentNotify() {
  var orderNo = $("mockNotifyOrderNo").value;
  var tradeNo = $("mockNotifyTradeNo").value || ("MOCK-" + Date.now());
  var payload = "verified=true&orderNo=" + encodeURIComponent(orderNo) +
    "&tradeNo=" + encodeURIComponent(tradeNo) +
    "&status=SUCCESS";
  api("/api/payment/notify/" + $("mockNotifyChannel").value, {
    method: "POST",
    body: { payload: payload }
  }).then(function (data) {
    toast(data.message || "回调已处理");
    switchView("callbacks");
  }).catch(function (err) { toast(err.message); });
}

function detailList(map) {
  var html = '<div class="detail-list">';
  var key;
  for (key in map) {
    html += '<div class="detail-item"><div class="k">' + escapeHtml(key) + '</div><div class="v">' + formatValue(map[key]) + '</div></div>';
  }
  html += "</div>";
  return html;
}

function statsGrid(stats) {
  stats = stats || {};
  return '<div class="metric-grid compact">' +
    metric("绑定APP", stats.bindingCount || 0) +
    metric("文件数", stats.fileCount || 0) +
    metric("空间", formatBytes(stats.usedBytes || 0)) +
    metric("套餐", stats.packageCount || 0) +
    metric("设备", stats.deviceCount || 0) +
    metric("会员", stats.memberCount || 0) +
    metric("订单", stats.orderCount || 0) +
    metric("已支付", stats.paidOrderCount || 0) +
    metric("收入", formatMoney(stats.paidAmountCents || 0)) +
    metric("启动", stats.launchCount || 0) +
    metric("登录", stats.loginCount || 0) +
    '</div>';
}

function sectionBlock(title, body) {
  return '<div class="subsection"><h4>' + escapeHtml(title) + '</h4>' + body + '</div>';
}

function compactTable(columns, rows) {
  rows = rows || [];
  return table(columns, rows.slice(0, 10));
}

function copyText(text) {
  if (!navigator.clipboard) {
    toast("当前浏览器不支持复制");
    return;
  }
  navigator.clipboard.writeText(String(text || "")).then(function () { toast("已复制"); })
    .catch(function (err) { toast(err.message); });
}

function copyEncodedText(text) {
  copyText(decodeURIComponent(text || ""));
}

function findById(rows, id) {
  var i;
  for (i = 0; i < rows.length; i++) {
    if (Number(rows[i].id) === Number(id)) return rows[i];
  }
  return null;
}

init();
