/* ACE Data operations and schemas are bundled from the public documentation. */
var aceOperations = [];
var aceDrafts = {};
var aceActiveOperation = '';
var aceRequestPending = false;
var aceEditorMode = 'form';

function openAceDataWorkbench(platformId) {
  api('/admin/api/ai-platforms/acedata/operations').then(function (operations) {
    aceOperations = operations;
    aceDrafts = {};
    aceActiveOperation = '';
    var categories = ['文字与多模态', '图片', '视频', '语音', '音乐', '任务查询'];
    openModal('ACE Data · 接口工作台',
      '<div class="ace-workbench" data-platform="' + platformId + '">' +
      '<div class="form-grid">' + select('aceCategory', '能力类型', categories.map(function (c) { return { value: c, label: c }; }), categories[0]) +
      select('aceOperation', '接口', [], '') + '</div>' +
      '<p id="aceDescription" class="muted"></p><p><a id="aceDocs" target="_blank" rel="noopener noreferrer">查看接口文档与参数说明 ↗</a></p>' +
      '<div class="ace-mode"><button id="aceFormMode" type="button" class="secondary" onclick="aceSetMode(\'form\')">参数表单</button><button id="aceJsonMode" type="button" class="secondary" onclick="aceSetMode(\'json\')">JSON</button></div>' +
      '<div id="aceFields" class="form-grid"></div>' +
      '<label id="aceJsonEditor" class="field" hidden>请求参数（JSON）<textarea id="aceParameters" class="ace-json" rows="14" spellcheck="false"></textarea></label>' +
      '<p class="muted">生成会消耗 ACE Data 额度。视频等长任务建议设置 async: true，保存 task_id 后到任务查询接口获取结果。当前支持非流式 JSON 请求。</p>' +
      '<details><summary>参数说明</summary><div id="aceSchema"></div></details>' +
      '<div id="aceResult" role="status" aria-live="polite"></div></div>',
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>' +
      '<button id="aceRun" type="button" onclick="runAceData(' + platformId + ')">发送请求</button>');
    $('aceCategory').addEventListener('change', aceFilterOperations);
    $('aceOperation').addEventListener('change', aceSelectOperation);
    aceEditorMode = 'form';
    aceFilterOperations();
  }).catch(function (error) { toast(error.message); });
}

function acePricingUnit(unit) {
  var normalized = String(unit || '').trim().toLowerCase();
  var labels = {
    '1m tokens': '百万词元', 'per 1m tokens': '百万词元',
    'per 1m bytes': '百万字节', 'per 1m characters': '百万字符',
    'per generation': '次', 'per image': '张', 'per query': '次查询',
    'per request': '次请求', 'per second': '秒'
  };
  return Object.prototype.hasOwnProperty.call(labels, normalized) ? labels[normalized] : (unit || '单位');
}

function acePricingSummary(row) {
  var pricing;
  try {
    pricing = JSON.parse(row.pricingJson || 'null');
  } catch (error) {
    return '价格数据不可用';
  }
  if (pricing === null) return 'ACE 目录未提供价格';
  if (typeof pricing !== 'object' || Array.isArray(pricing)) return '价格数据不可用';
  var shortPrice = acePricingText(row, pricing, formatAceBalance);
  var fullPrice = acePricingText(row, pricing, String);
  return '<span title="' + escapeAttr(fullPrice) + '">' + escapeHtml(shortPrice) + '</span>';
}

function acePricingText(row, pricing, formatAmount) {
  if (pricing.kind === 'tokens') {
    return '输入 ' + (pricing.input_credits == null ? '—' : formatAmount(pricing.input_credits) + 'P') +
      ' · 输出 ' + (pricing.output_credits == null ? '—' : formatAmount(pricing.output_credits) + 'P') + ' /' + acePricingUnit('1M tokens');
  }
  if (pricing.min_credits != null || pricing.max_credits != null) {
    var minimum = pricing.min_credits == null ? pricing.max_credits : pricing.min_credits;
    var maximum = pricing.max_credits == null ? pricing.min_credits : pricing.max_credits;
    var low = formatAmount(minimum);
    var high = formatAmount(maximum);
    var amount = low === high ? low : low + '~' + high;
    return amount + 'P /' + acePricingUnit(row.unit) + (pricing.estimated ? '（估算）' : '');
  }
  return 'ACE 目录未提供价格';
}

function acePricingModelTable(models) {
  return table([
    { title: '供应商', key: 'providerName' },
    { title: '模型', key: 'modelName' },
    { title: 'ACE 价格', render: acePricingSummary },
    { title: '类型', key: 'modality' }
  ], models);
}

function loadAcePricingIntoDetail(block, platformId) {
  return api('/admin/api/ai-platforms/acedata/prices').then(function (catalog) {
    if (!block.isConnected) return;
    var models = catalog.models || [];
    if (!models.length) {
      block.innerHTML = '<p class="muted">ACE 模型价格目录暂无数据</p>' +
        '<button type="button" class="secondary small" onclick="openAcePricingCatalog(' + Number(platformId) + ')">打开 ACE 价格</button>';
      return;
    }
    block.innerHTML = acePricingModelTable(models);
  }).catch(function (error) {
    if (block.isConnected) block.textContent = error.message || '价格读取失败';
  });
}

function openAcePricingCatalog(platformId) {
  api('/admin/api/ai-platforms/acedata/prices').then(function (catalog) {
    var models = catalog.models || [];
    var rates = catalog.rates || [];
    var body = '<div class="ace-pricing-catalog"><div class="ace-pricing-meta">' +
      '<span>' + models.length + ' 个模型</span><span>最近同步：' + escapeHtml(catalog.syncedAt || '尚未同步') + '</span></div>' +
      '<p class="muted">用户扣点按平台配置的倍率从 ACE 点数（P）折算。</p>' +
      '<section><strong>充值档位折算</strong>' + table([
        { title: '点数（P）', key: 'amount' }, { title: '价格', render: function (r) { return '$' + escapeHtml(r.price); } },
        { title: '每 1 P', render: function (r) { return '$' + escapeHtml(r.rate); } }
      ], rates) + '</section><section><strong>模型价格</strong>' +
      acePricingModelTable(models) + '</section></div>';
    openModal('ACE 模型价格', body,
      '<button class="secondary" type="button" onclick="closeModal()">关闭</button>' +
      '<button type="button" onclick="refreshAcePricingCatalog(' + platformId + ')">立即同步</button>');
  }).catch(function (error) { toast(error.message); });
}

function refreshAcePricingCatalog(platformId) {
  api('/admin/api/ai-platforms/acedata/prices/refresh', { method: 'POST' }).then(function (result) {
    toast('已同步 ' + result.modelCount + ' 个 ACE 模型价格');
    openAcePricingCatalog(platformId);
  }).catch(function (error) { toast(error.message); });
}

function aceSaveDraft() {
  if (!aceActiveOperation || !$('aceParameters')) return;
  if (aceEditorMode === 'form') aceSyncJsonFromForm();
  aceDrafts[aceActiveOperation] = $('aceParameters').value;
}

function aceSetMode(mode) {
  if (mode === 'json' && aceEditorMode === 'form' && !aceSyncJsonFromForm()) return;
  if (mode === 'form' && aceEditorMode === 'json' && !aceSyncFormFromJson()) return;
  aceEditorMode = mode;
  $('aceFields').hidden = mode !== 'form';
  $('aceJsonEditor').hidden = mode !== 'json';
  $('aceFormMode').disabled = mode === 'form';
  $('aceJsonMode').disabled = mode === 'json';
}

function aceFieldMarkup(name, property, value, required) {
  var id = 'aceField' + name.replace(/[^a-zA-Z0-9]/g, '_');
  var label = escapeHtml(name) + (required ? ' *' : '');
  var description = property.description ? '<small class="muted">' + escapeHtml(property.description) + '</small>' : '';
  var fieldType = property.type || (property.$ref || property.oneOf || property.anyOf ? 'object' : 'string');
  var attribute = ' id="' + id + '" data-ace-field="' + escapeAttr(name) + '" data-ace-type="' + escapeAttr(fieldType) + '"';
  var control;
  if (property.enum && property.enum.length) {
    control = '<select' + attribute + '><option value="">不填写</option>' + property.enum.map(function (option) {
      return '<option value="' + escapeAttr(String(option)) + '"' + (String(value) === String(option) ? ' selected' : '') + '>' + escapeHtml(String(option)) + '</option>';
    }).join('') + '</select>';
  } else if (property.type === 'boolean') {
    control = '<select' + attribute + '><option value="">不填写</option><option value="true"' + (value === true ? ' selected' : '') + '>是</option><option value="false"' + (value === false ? ' selected' : '') + '>否</option></select>';
  } else if (property.type === 'object' || property.type === 'array' || property.$ref || property.oneOf || property.anyOf || /prompt|message|text|lyrics|script/i.test(name)) {
    control = '<textarea rows="' + ((property.type === 'object' || property.type === 'array') ? '4' : '3') + '"' + attribute + ' spellcheck="false">' + escapeHtml(value == null ? '' : (typeof value === 'object' ? JSON.stringify(value, null, 2) : String(value))) + '</textarea>';
  } else {
    var numeric = property.type === 'integer' || property.type === 'number';
    control = '<input' + attribute + ' type="' + (numeric ? 'number' : 'text') + '"' + (numeric ? ' step="' + (property.type === 'integer' ? '1' : 'any') + '"' : '') + ' value="' + escapeAttr(value == null ? '' : String(value)) + '">';
  }
  return '<label class="field">' + label + control + description + '</label>';
}

function aceRenderFields(operation, values) {
  var schema = aceResolveSchema(operation.schema, operation);
  var properties = schema.properties || {};
  $('aceFields').innerHTML = Object.keys(properties).sort(function (a, b) {
    return (properties[a].rank || 999) - (properties[b].rank || 999);
  }).map(function (name) {
    return aceFieldMarkup(name, properties[name], values[name], (schema.required || []).indexOf(name) >= 0);
  }).join('');
}

function aceReadFields() {
  var values = {};
  var previous = parseJsonObject($('aceParameters').value || '{}');
  Object.keys(previous).forEach(function (key) { values[key] = previous[key]; });
  Array.prototype.forEach.call($('aceFields').querySelectorAll('[data-ace-field]'), function (field) {
    var name = field.getAttribute('data-ace-field');
    var type = field.getAttribute('data-ace-type');
    var value = field.value.trim();
    if (!value) { delete values[name]; return; }
    if (type === 'boolean') values[name] = value === 'true';
    else if (type === 'integer' || type === 'number') {
      if (!Number.isFinite(Number(value)) || (type === 'integer' && !Number.isInteger(Number(value)))) throw new Error(name + ' 必须是有效数字');
      values[name] = Number(value);
    } else if (type === 'object' || type === 'array') {
      try { values[name] = JSON.parse(value); } catch (error) { throw new Error(name + ' 必须是有效 JSON'); }
    } else values[name] = value;
  });
  return values;
}

function aceSyncJsonFromForm() {
  try { $('aceParameters').value = JSON.stringify(aceReadFields(), null, 2); return true; }
  catch (error) { toast(error.message); return false; }
}

function aceSyncFormFromJson() {
  var values;
  try {
    values = JSON.parse($('aceParameters').value);
    if (!values || Array.isArray(values) || typeof values !== 'object') throw new Error();
  } catch (error) { toast('请求参数必须是有效的 JSON 对象'); return false; }
  var operation = aceOperations.find(function (item) { return item.id === aceActiveOperation; });
  if (operation) aceRenderFields(operation, values);
  return true;
}

function aceFilterOperations() {
  aceSaveDraft();
  var category = $('aceCategory').value;
  $('aceOperation').innerHTML = aceOperations.filter(function (o) { return aceCategoryOf(o) === category; }).map(function (o) {
    return '<option value="' + escapeAttr(o.id) + '">' + escapeHtml(o.title) + '</option>';
  }).join('');
  aceSelectOperation();
}

function aceCategoryOf(operation) {
  if (operation.category !== '音频与音乐') return operation.category;
  return /^(fish-|openai-audio-)/.test(operation.id) ? '语音' : '音乐';
}

function aceResolveSchema(schema, operation) {
  if (schema && schema.$ref && schema.$ref.indexOf('#/components/schemas/') === 0) {
    return ((operation.components || {}).schemas || {})[schema.$ref.split('/').pop()] || schema;
  }
  return schema || {};
}

function aceExample(schema, operation, depth) {
  schema = aceResolveSchema(schema, operation);
  if (depth > 6) return null;
  if (schema.example !== undefined) return schema.example;
  if (schema.default !== undefined) return schema.default;
  if (schema.enum && schema.enum.length) return schema.enum[0];
  if (schema.oneOf || schema.anyOf) return aceExample((schema.oneOf || schema.anyOf)[0], operation, depth + 1);
  if (schema.type === 'object' || schema.properties) {
    var result = {};
    (schema.required || []).forEach(function (key) { result[key] = aceExample((schema.properties || {})[key], operation, depth + 1); });
    // Include documented examples for optional fields to make the template useful.
    Object.keys(schema.properties || {}).forEach(function (key) {
      var property = schema.properties[key];
      if (result[key] === undefined && (property.example !== undefined || key === 'model')) result[key] = aceExample(property, operation, depth + 1);
    });
    return result;
  }
  if (schema.type === 'array') return [aceExample(schema.items, operation, depth + 1)];
  if (schema.type === 'boolean') return false;
  if (schema.type === 'number' || schema.type === 'integer') return schema.minimum || 1;
  return '';
}

function aceSelectOperation() {
  aceSaveDraft();
  var operation = aceOperations.find(function (o) { return o.id === $('aceOperation').value; });
  if (!operation) return;
  aceActiveOperation = operation.id;
  $('aceDescription').textContent = operation.description;
  $('aceDocs').href = operation.docs;
  var example = aceExample(operation.schema, operation, 0) || {};
  if (example.stream !== undefined) example.stream = false;
  if (operation.category === '视频' && operation.schema.properties && operation.schema.properties.async) example.async = true;
  $('aceParameters').value = aceDrafts[operation.id] || JSON.stringify(example, null, 2);
  aceSyncFormFromJson();
  aceSetMode(aceEditorMode);
  var schema = aceResolveSchema(operation.schema, operation);
  $('aceSchema').innerHTML = table([
    { title: '参数', render: function (r) { return escapeHtml(r.name) + ((schema.required || []).indexOf(r.name) >= 0 ? ' *' : ''); } },
    { title: '类型', render: function (r) { return escapeHtml(r.type || (r.$ref ? 'object' : '')); } },
    { title: '说明', render: function (r) { return escapeHtml(r.description || '') + (r.enum ? ' · ' + escapeHtml(r.enum.join(' / ')) : ''); } }
  ], Object.keys(schema.properties || {}).map(function (key) { return Object.assign({ name: key }, schema.properties[key]); }));
}

function runAceData(platformId) {
  if (aceRequestPending) return;
  if (aceEditorMode === 'form' && !aceSyncJsonFromForm()) return;
  var parameters;
  try {
    parameters = JSON.parse($('aceParameters').value);
    if (!parameters || Array.isArray(parameters) || typeof parameters !== 'object') throw new Error();
  } catch (error) { toast('请求参数必须是有效的 JSON 对象'); return; }
  var operation = $('aceOperation').value;
  var selected = aceOperations.find(function (item) { return item.id === operation; });
  var required = selected ? (aceResolveSchema(selected.schema, selected).required || []) : [];
  var missing = required.filter(function (name) { return parameters[name] === undefined || parameters[name] === null || parameters[name] === ''; });
  if (missing.length) { toast('请填写必填参数：' + missing.join('、')); return; }
  var resultElement = $('aceResult');
  var runButton = $('aceRun');
  aceRequestPending = true;
  runButton.disabled = true;
  resultElement.textContent = '请求处理中，请勿重复提交…';
  api('/admin/api/ai-platforms/' + platformId + '/acedata/invoke', { method: 'POST', body: { operation: operation, parameters: parameters } })
    .then(function (result) {
      // Keep results attached to their original workbench when a modal is closed.
      resultElement.innerHTML = '<h3>' + escapeHtml(operation) + ' · 返回结果</h3><pre class="ace-json ace-result">' + escapeHtml(JSON.stringify(result, null, 2)) + '</pre>';
      if (result && result.base64 && /^(audio|image|video)\/[a-z0-9.+-]+$/i.test(result.contentType || '')) {
        var link = document.createElement('a');
        link.href = 'data:' + result.contentType + ';base64,' + result.base64;
        link.download = 'acedata-result.' + result.contentType.split('/')[1];
        link.textContent = '下载生成文件';
        resultElement.prepend(link);
      }
      // Only expose safe, absolute HTTP(S) result links.
      var urls = [];
      function collect(value, depth) {
        if (depth > 12 || urls.length >= 20) return;
        if (typeof value === 'string' && /^https?:\/\/\S+$/i.test(value)) {
          try { var url = new URL(value); if (url.protocol === 'https:' || url.protocol === 'http:') urls.push(url.href); } catch (e) { /* Ignore invalid URLs. */ }
        } else if (value && typeof value === 'object') Object.keys(value).forEach(function (k) { collect(value[k], depth + 1); });
      }
      collect(result, 0);
      urls.filter(function (url, index) { return urls.indexOf(url) === index; }).forEach(function (url) {
        var link = document.createElement('a'); link.href = url; link.target = '_blank'; link.rel = 'noopener noreferrer';
        link.textContent = '打开结果文件 ↗'; link.className = 'ace-result-link'; resultElement.appendChild(link);
      });
    }).catch(function (error) { resultElement.textContent = error.message; })
    .finally(function () { aceRequestPending = false; runButton.disabled = false; });
}
