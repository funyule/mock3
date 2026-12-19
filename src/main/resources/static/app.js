const state = {
  projects: [],
  project: null,
  apis: [],
  api: null,
  responses: [],
  selectedRuleId: null,
  user: null,
  token: localStorage.getItem("mockToken") || ""
};

const view = document.getElementById("view");
const banner = document.getElementById("banner");
const dialog = document.getElementById("dialog");
const dialogForm = document.getElementById("dialog-form");
const dialogFields = document.getElementById("dialog-fields");
const dialogTitle = document.getElementById("dialog-title");
const primaryAction = document.getElementById("primary-action");

function showBanner(message, ok) {
  banner.textContent = message;
  banner.classList.toggle("hidden", !message);
  banner.classList.toggle("ok", !!ok);
}

function canEditProject(project) {
  return !!(project && (project.canEdit === true || project.permission === "edit" || (state.user && state.user.roleId === "admin")));
}

function isAdmin() {
  return !!(state.user && state.user.roleId === "admin");
}

function showLogin(message) {
  state.user = null;
  state.token = "";
  localStorage.removeItem("mockToken");
  document.getElementById("app-shell").classList.add("hidden");
  document.getElementById("login-page").classList.remove("hidden");
  const error = document.getElementById("login-error");
  error.textContent = message || "";
  error.classList.toggle("hidden", !message);
}

function showApp() {
  document.getElementById("login-page").classList.add("hidden");
  document.getElementById("app-shell").classList.remove("hidden");
  const user = state.user || {};
  const role = user.roleId === "admin" ? "管理员" : "普通用户";
  document.getElementById("current-user").textContent = (user.username || "") + " · " + role;
  document.getElementById("nav-users").classList.toggle("hidden", user.roleId !== "admin");
}

async function api(path, options) {
  const headers = Object.assign({ "Content-Type": "application/json" }, (options && options.headers) || {});
  if (state.token) headers.Authorization = state.token;
  const response = await fetch(path, Object.assign({}, options || {}, { headers: headers }));
  const text = await response.text();
  let body = null;
  try { body = text ? JSON.parse(text) : null; } catch (e) { body = { msg: text }; }
  if (path !== "/auth/login" && (response.status === 401 || (body && body.code === 401))) {
    showLogin("请先登录");
    throw new Error("请先登录");
  }
  if (!response.ok || (body && body.success === false) || (body && body.code && body.code !== 0)) {
    const message = (body && (body.msg || body.message)) || ("请求失败 " + response.status);
    throw new Error(message);
  }
  return body ? body.data : null;
}

function enabledPill(value) {
  const on = Number(value) === 1;
  return '<span class="pill ' + (on ? "on" : "off") + '">' + (on ? "启用" : "停用") + "</span>";
}

function mockUrl(project, path) {
  const prefix = project.urlPrefix;
  const apiPath = path && path.startsWith("/") ? path : "/" + (path || "");
  return "/mock/" + prefix + (apiPath === "/" ? "" : apiPath);
}

async function loadProjects() {
  const page = await api("/system/modules?current=1&size=100");
  state.projects = (page && page.records) || [];
  state.project = null;
  state.api = null;
  renderProjects();
}

function renderProjects() {
  document.getElementById("page-title").textContent = "项目";
  document.getElementById("page-desc").textContent = "每个项目有独立的 URL 前缀。相同路径可以出现在不同项目中。";
  primaryAction.textContent = "新建项目";
  primaryAction.classList.toggle("hidden", !isAdmin());
  primaryAction.onclick = () => openProjectDialog();

  if (!state.projects.length) {
    view.innerHTML = '<div class="card"><p style="padding:18px" class="muted">还没有项目。先新建一个项目。</p></div>';
    return;
  }

  const rows = state.projects.map((project) => {
    const id = project.id;
    return "<tr>" +
      "<td><button class=\"btn\" data-open=\"" + id + "\">" + escapeHtml(project.name) + "</button></td>" +
      "<td><code>/mock/" + escapeHtml(project.urlPrefix || "") + "</code></td>" +
      "<td>" + escapeHtml(project.description || "") + "</td>" +
      "<td>" + enabledPill(project.enabled) + "</td>" +
      "<td class=\"row-actions\">" +
        (canEditProject(project) ? "<button class=\"btn\" data-edit=\"" + id + "\">编辑</button>" +
        "<button class=\"btn\" data-toggle=\"" + id + "\">" + (Number(project.enabled) === 1 ? "停用" : "启用") + "</button>" +
        "<button class=\"btn danger\" data-del=\"" + id + "\">删除</button>" : "<span class=\"muted\">只读</span>") +
      "</td></tr>";
  }).join("");

  view.innerHTML = '<div class="card"><table><thead><tr><th>项目</th><th>前缀</th><th>描述</th><th>状态</th><th>操作</th></tr></thead><tbody>' + rows + "</tbody></table></div>";

  view.querySelectorAll("[data-open]").forEach((btn) => btn.onclick = () => openProject(btn.dataset.open));
  view.querySelectorAll("[data-edit]").forEach((btn) => btn.onclick = () => {
    const project = state.projects.find((item) => String(item.id) === String(btn.dataset.edit));
    openProjectDialog(project);
  });
  view.querySelectorAll("[data-toggle]").forEach((btn) => btn.onclick = () => toggleProject(btn.dataset.toggle));
  view.querySelectorAll("[data-del]").forEach((btn) => btn.onclick = () => deleteProject(btn.dataset.del));
}

async function openProject(id) {
  state.project = await api("/system/modules/" + id);
  const page = await api("/system/urls?current=1&size=100&moduleId=" + encodeURIComponent(id));
  state.apis = (page && page.records) || [];
  state.api = null;
  renderApis();
}

function renderApis() {
  const project = state.project;
  document.getElementById("page-title").textContent = project.name;
  document.getElementById("page-desc").textContent = "Mock 入口 /mock/" + project.urlPrefix + " 。停用项目或接口后，该地址不再返回已保存的响应。";
  primaryAction.textContent = "新建接口";
  primaryAction.classList.toggle("hidden", !canEditProject(project));
  primaryAction.onclick = () => openApiDialog();

  const rows = state.apis.map((item) => {
    return "<tr>" +
      "<td><button class=\"btn\" data-open=\"" + item.id + "\">" + escapeHtml(item.name) + "</button></td>" +
      "<td>" + escapeHtml(item.httpMethod || "—") + "</td>" +
      "<td><code>" + escapeHtml(item.url) + "</code></td>" +
      "<td>" + escapeHtml(item.description || "") + "</td>" +
      "<td>" + enabledPill(item.enabled) + "</td>" +
      "<td class=\"row-actions\">" +
        (canEditProject(project) ? "<button class=\"btn\" data-edit=\"" + item.id + "\">编辑</button>" +
        "<button class=\"btn\" data-copy=\"" + item.id + "\">复制</button>" +
        "<button class=\"btn\" data-toggle=\"" + item.id + "\">" + (Number(item.enabled) === 1 ? "停用" : "启用") + "</button>" +
        "<button class=\"btn danger\" data-del=\"" + item.id + "\">删除</button>" : "<span class=\"muted\">只读</span>") +
      "</td></tr>";
  }).join("");

  view.innerHTML = '<div class="crumb"><button id="back-projects">返回项目</button></div>' +
    '<div class="card"><table><thead><tr><th>接口</th><th>方法</th><th>路径</th><th>描述</th><th>状态</th><th>操作</th></tr></thead><tbody>' +
    (rows || '<tr><td colspan="6" class="muted">这个项目还没有接口。</td></tr>') +
    "</tbody></table></div>" +
    (isAdmin() ? '<div class="card stack" id="member-panel" style="padding:16px;margin-top:16px"><h3 style="margin:0">项目成员</h3><p class="hint">管理员可以添加、移除成员，并设置查看或编辑权限。</p><div id="member-list" class="hint">加载中...</div><div class="member-row"><input id="member-username" placeholder="用户名"/><select id="member-permission"><option value="view">查看</option><option value="edit">编辑</option></select><button class="btn" id="add-member" type="button">添加成员</button><span></span></div></div>' : "");

  document.getElementById("back-projects").onclick = loadProjects;
  if (isAdmin()) loadMembers().catch((e) => showBanner(e.message, false));
  view.querySelectorAll("[data-open]").forEach((btn) => btn.onclick = () => openApi(btn.dataset.open));
  view.querySelectorAll("[data-edit]").forEach((btn) => btn.onclick = () => {
    const item = state.apis.find((apiItem) => String(apiItem.id) === String(btn.dataset.edit));
    openApiDialog(item);
  });
  view.querySelectorAll("[data-copy]").forEach((btn) => btn.onclick = () => copyApi(btn.dataset.copy));
  view.querySelectorAll("[data-toggle]").forEach((btn) => btn.onclick = () => toggleApi(btn.dataset.toggle));
  view.querySelectorAll("[data-del]").forEach((btn) => btn.onclick = () => deleteApi(btn.dataset.del));
}

async function openApi(id) {
  state.api = await api("/system/urls/" + id);
  const page = await api("/system/response?current=1&size=200&urlId=" + encodeURIComponent(id));
  state.responses = (page && page.records) || [];
  if (!state.responses.some((item) => String(item.id) === String(state.selectedRuleId))) {
    state.selectedRuleId = state.responses[0] ? state.responses[0].id : null;
  }
  renderApiDetail();
}

function currentResponse() {
  return state.responses.find((item) => String(item.id) === String(state.selectedRuleId)) || state.responses[0] || null;
}

function conditionRows(rules) {
  const list = rules && rules.length ? rules : [];
  if (!list.length) {
    return '<p class="hint" id="no-conditions">没有条件时，这条规则匹配该方法和路径的全部请求。兜底规则只在其他规则都未命中时使用。</p>';
  }
  return list.map((rule, index) => conditionRow(rule, index)).join("");
}

function conditionRow(rule, index) {
  const location = rule.location || "query";
  const operator = rule.operator || "exact";
  return '<div class="condition-row" data-condition="' + index + '">' +
    '<select class="cond-location">' +
      option("query", "Query", location) + option("header", "Header", location) +
      option("body", "Body", location) + option("path", "路径参数", location) +
    "</select>" +
    '<input class="cond-name" placeholder="名称，Body 可留空" value="' + escapeAttr(rule.name || "") + '"/>' +
    '<select class="cond-operator">' +
      option("exact", "精确", operator) + option("fuzzy", "模糊", operator) + option("regex", "正则", operator) +
    "</select>" +
    '<input class="cond-value" placeholder="期望值" value="' + escapeAttr(rule.value || "") + '"/>' +
    '<button type="button" class="btn" data-remove-condition="' + index + '">删除</button>' +
  "</div>";
}

function option(value, label, selected) {
  return '<option value="' + value + '"' + (value === selected ? " selected" : "") + ">" + label + "</option>";
}

function readConditions() {
  return Array.prototype.map.call(view.querySelectorAll(".condition-row"), (row) => ({
    location: row.querySelector(".cond-location").value,
    name: row.querySelector(".cond-name").value,
    operator: row.querySelector(".cond-operator").value,
    value: row.querySelector(".cond-value").value
  }));
}

function pathParamNames(path) {
  const names = [];
  String(path || "").replace(/\{([^{}]+)\}/g, (_, name) => { names.push(name); return _; });
  return names;
}

function renderApiDetail() {
  const project = state.project;
  const item = state.api;
  const response = currentResponse();
  const method = response ? response.httpMethod : "GET";
  const status = response ? response.httpStatus : 200;
  const content = response ? (response.content || "") : "{\n  \"ok\": true\n}";
  const url = mockUrl(project, item.url);
  const rules = state.responses.map((rule) => {
    const selected = String(rule.id) === String(response && response.id);
    const flags = (Number(rule.fallback) === 1 ? "兜底 " : "") + "优先级 " + (rule.priority == null ? 0 : rule.priority);
    return '<button class="rule-item' + (selected ? " active" : "") + '" data-rule="' + rule.id + '">' +
      escapeHtml(rule.name || rule.httpMethod) +
      '<span>' + escapeHtml(rule.httpMethod + " · " + flags + (Number(rule.enable) === 1 ? " · 启用" : " · 停用")) + "</span></button>";
  }).join("");

  document.getElementById("page-title").textContent = item.name;
  document.getElementById("page-desc").textContent = url;
  primaryAction.textContent = canEditProject(project) ? "保存规则" : "只读";
  primaryAction.classList.toggle("hidden", !canEditProject(project));
  primaryAction.onclick = saveResponse;

  const paramFields = pathParamNames(item.url).map((name) =>
    '<div class="field"><label>路径参数 ' + escapeHtml(name) + '</label><input class="call-path" data-path-name="' + escapeAttr(name) + '"/></div>'
  ).join("");

  view.innerHTML = '<div class="crumb"><button id="back-apis">返回接口列表</button></div>' +
    '<div class="panel">' +
      '<div class="card stack" style="padding:16px">' +
        '<div class="field"><label>接口名称</label><input id="api-name" value="' + escapeAttr(item.name) + '"/></div>' +
        '<div class="field"><label>描述</label><input id="api-desc" value="' + escapeAttr(item.description || "") + '"/></div>' +
        '<div class="field"><label>路径</label><input id="api-path" value="' + escapeAttr(item.url) + '"/></div>' +
        (canEditProject(project) ? '<div class="row-actions"><button class="btn" id="save-api">保存接口</button></div>' : '<p class="hint">当前是查看权限，可以打开项目和接口，但不能保存修改。</p>') +
        '<div class="rule-list">' + (rules || '<p class="hint">还没有规则。</p>') + "</div>" +
        (canEditProject(project) ? '<div class="row-actions">' +
          '<button class="btn" id="add-rule">新增规则</button>' +
          '<button class="btn danger" id="delete-rule">删除当前规则</button>' +
        "</div>" : "") +
        '<div class="field"><label>规则名称</label><input id="rule-name" value="' + escapeAttr(response ? (response.name || "") : "") + '"/></div>' +
        '<div class="field"><label>方法</label><select id="api-method">' +
          ["GET", "POST", "PUT", "DELETE", "PATCH"].map((m) => '<option' + (m === method ? " selected" : "") + ">" + m + "</option>").join("") +
        "</select></div>" +
        '<div class="field"><label>状态码</label><input id="api-status" type="number" value="' + escapeAttr(status) + '"/></div>' +
        '<div class="field"><label>优先级（数值越大越先匹配）</label><input id="rule-priority" type="number" value="' + escapeAttr(response && response.priority != null ? response.priority : 0) + '"/></div>' +
        '<label class="check"><input id="rule-fallback" type="checkbox"' + (response && Number(response.fallback) === 1 ? " checked" : "") + "/> 作为兜底响应</label>" +
        '<label class="check"><input id="rule-enable" type="checkbox"' + (!response || Number(response.enable) === 1 ? " checked" : "") + "/> 启用这条规则</label>" +
        '<div class="field"><label>匹配条件</label><div id="condition-list">' + conditionRows(response ? response.matchRules : []) + "</div>" +
          '<button class="btn" id="add-condition" type="button">添加条件</button></div>' +
        '<div class="field"><label>响应头</label><div id="response-header-list">' + responseHeaderRows(response ? response.customHeader : []) + "</div>" +
          '<button class="btn" id="add-response-header" type="button">添加响应头</button></div>' +
        '<div class="field"><label>响应体（静态 JSON 或 Mock.js 模板）</label>' +
          '<div class="json-editor"><pre id="api-body-highlight"></pre><textarea id="api-body" spellcheck="false">' + escapeHtml(content) + "</textarea></div></div>" +
        '<div class="row-actions">' +
          '<button class="btn" id="format-body" type="button">格式化</button>' +
          '<button class="btn" id="validate-rule" type="button">校验规则</button>' +
          (canEditProject(project) ? '<button class="btn primary" id="save-rule">保存规则</button>' : "") +
          '<button class="btn" id="preview-response">预览</button>' +
        "</div>" +
        '<div id="editor-status" class="hint">编辑后会自动预览。</div>' +
        '<div id="preview-result" class="try-box">尚未预览</div>' +
        '<p class="hint">同一方法和路径可以有多条规则。先按优先级匹配条件，全部未命中时返回兜底响应。支持精确、模糊和正则。自定义 JavaScript 会被拒绝。保存后下一次 Mock 请求立即生效。</p>' +
      "</div>" +
      '<div class="card stack" style="padding:16px">' +
        "<h3 style=\"margin:0\">调用 Mock</h3>" +
        '<p class="hint">' + escapeHtml(method + " " + url) + "</p>" +
        paramFields +
        '<div class="field"><label>Query，例如 type=vip</label><input id="call-query"/></div>' +
        '<div class="field"><label>Header 名</label><input id="call-header-name" placeholder="X-Role"/></div>' +
        '<div class="field"><label>Header 值</label><input id="call-header-value"/></div>' +
        '<div class="field"><label>请求体</label><textarea id="call-body"></textarea></div>' +
        '<button class="btn primary" id="call-mock">发送请求</button>' +
        '<div id="try-status" class="hint">尚未调用</div>' +
        '<div id="try-rule" class="hint">命中规则：—</div>' +
        '<div class="field"><label>响应头</label><pre id="try-headers" class="try-box compact">尚未调用</pre></div>' +
        '<div class="field"><label>响应体</label><pre id="try-result" class="try-box">尚未调用</pre></div>' +
      "</div>" +
    "</div>";

  document.getElementById("back-apis").onclick = () => openProject(project.id);
  if (document.getElementById("save-api")) document.getElementById("save-api").onclick = saveApiMeta;
  if (document.getElementById("save-rule")) document.getElementById("save-rule").onclick = saveResponse;
  document.getElementById("preview-response").onclick = previewResponse;
  document.getElementById("format-body").onclick = formatBody;
  document.getElementById("validate-rule").onclick = validateRule;
  document.getElementById("add-response-header").onclick = () => {
    document.getElementById("response-header-list").insertAdjacentHTML("beforeend", responseHeaderRow({}));
    bindResponseHeaderRemovers();
  };
  bindJsonEditor();
  bindResponseHeaderRemovers();
  schedulePreview();
  document.getElementById("call-mock").onclick = callMock;
  if (document.getElementById("add-rule")) document.getElementById("add-rule").onclick = addRule;
  if (document.getElementById("delete-rule")) document.getElementById("delete-rule").onclick = deleteRule;
  document.getElementById("add-condition").onclick = () => {
    const list = document.getElementById("condition-list");
    const empty = document.getElementById("no-conditions");
    if (empty) empty.remove();
    list.insertAdjacentHTML("beforeend", conditionRow({}, list.querySelectorAll(".condition-row").length));
    bindConditionRemovers();
  };
  view.querySelectorAll("[data-rule]").forEach((btn) => btn.onclick = () => {
    state.selectedRuleId = btn.dataset.rule;
    renderApiDetail();
  });
  bindConditionRemovers();
  if (!canEditProject(project)) lockRuleEditor();
}

function lockRuleEditor() {
  view.querySelectorAll("input, select, textarea, button").forEach((el) => {
    if (el.id === "back-apis" || el.id === "call-mock" || el.id === "preview-response" || el.id === "format-body" || el.id === "validate-rule") return;
    if (el.closest(".card") && el.closest(".card").querySelector("#call-mock")) return;
    if (el.dataset.rule) return;
    el.disabled = true;
  });
}

function bindConditionRemovers() {
  view.querySelectorAll("[data-remove-condition]").forEach((btn) => btn.onclick = () => {
    const kept = readConditions().filter((_, index) => String(index) !== String(btn.dataset.removeCondition));
    document.getElementById("condition-list").innerHTML = conditionRows(kept);
    bindConditionRemovers();
  });
}

function responseHeaderRow(header) {
  return '<div class="header-row">' +
    '<input class="resp-header-name" placeholder="Header 名" value="' + escapeAttr(header && header.name || "") + '"/>' +
    '<input class="resp-header-value" placeholder="Header 值" value="' + escapeAttr(header && header.value || "") + '"/>' +
    '<button type="button" class="btn" data-remove-header>删除</button>' +
  "</div>";
}

function responseHeaderRows(headers) {
  const list = headers && headers.length ? headers : [];
  return list.map((header) => responseHeaderRow(header)).join("");
}

function readResponseHeaders() {
  return Array.prototype.map.call(view.querySelectorAll(".header-row"), (row) => ({
    name: row.querySelector(".resp-header-name").value.trim(),
    value: row.querySelector(".resp-header-value").value
  })).filter((header) => header.name);
}

function bindResponseHeaderRemovers() {
  view.querySelectorAll("[data-remove-header]").forEach((btn) => btn.onclick = () => {
    btn.parentElement.remove();
  });
}

function highlightJson(text) {
  const source = String(text == null ? "" : text);
  let html = "";
  const pattern = /("(?:\\.|[^"\\])*")(\s*:)?|\b(true|false|null)\b|-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?/g;
  let last = 0;
  let match;
  while ((match = pattern.exec(source))) {
    html += escapeHtml(source.slice(last, match.index));
    if (match[1] && match[2]) {
      html += '<span class="tok-key">' + escapeHtml(match[1]) + "</span>" + escapeHtml(match[2]);
    } else if (match[1]) {
      const inner = match[1];
      const cls = inner.indexOf("@") >= 0 ? "tok-placeholder" : "tok-string";
      html += '<span class="' + cls + '">' + escapeHtml(inner) + "</span>";
    } else if (match[3]) {
      html += '<span class="tok-literal">' + escapeHtml(match[3]) + "</span>";
    } else {
      html += '<span class="tok-number">' + escapeHtml(match[0]) + "</span>";
    }
    last = match.index + match[0].length;
  }
  html += escapeHtml(source.slice(last));
  return html || " ";
}

function syncHighlight() {
  const input = document.getElementById("api-body");
  const highlight = document.getElementById("api-body-highlight");
  if (!input || !highlight) return;
  highlight.innerHTML = highlightJson(input.value) + "\n";
  highlight.scrollTop = input.scrollTop;
  highlight.scrollLeft = input.scrollLeft;
}

function bindJsonEditor() {
  const input = document.getElementById("api-body");
  if (!input) return;
  syncHighlight();
  input.oninput = () => {
    syncHighlight();
    schedulePreview();
  };
  input.onscroll = () => syncHighlight();
}

let previewTimer = null;
let previewSeq = 0;
function schedulePreview() {
  clearTimeout(previewTimer);
  previewTimer = setTimeout(() => previewResponse(true), 400);
}

function showEditorMessage(message, ok) {
  const status = document.getElementById("editor-status");
  const box = document.getElementById("preview-result");
  if (status) status.textContent = message;
  if (box && !ok) box.textContent = message;
  showBanner(message, ok);
}

function formatBody() {
  const input = document.getElementById("api-body");
  const status = document.getElementById("editor-status");
  try {
    input.value = JSON.stringify(JSON.parse(input.value), null, 2);
    syncHighlight();
    status.textContent = "已格式化。";
    schedulePreview();
  } catch (e) {
    status.textContent = "无法格式化：响应体不是合法 JSON。";
    showBanner("无法格式化：响应体不是合法 JSON。", false);
  }
}

function localRuleError() {
  const status = Number(document.getElementById("api-status").value);
  if (!status || status < 100 || status > 599) return "状态码必须在 100 到 599 之间";
  const body = document.getElementById("api-body").value;
  try {
    JSON.parse(body);
  } catch (e) {
    if (/\bfunction\b|=>|\beval\s*\(/i.test(body)) {
      return "不支持自定义 JavaScript，请使用 Mock.js 模板";
    }
    return "响应体必须是 JSON 或 Mock.js JSON 模板";
  }
  const headers = Array.prototype.map.call(view.querySelectorAll(".header-row"), (row) => row.querySelector(".resp-header-name").value.trim());
  if (headers.some((name, index) => !name && view.querySelectorAll(".resp-header-value")[index].value)) {
    return "响应头名称不能为空";
  }
  return "";
}

async function validateRule() {
  clearTimeout(previewTimer);
  const seq = ++previewSeq;
  const local = localRuleError();
  if (local) {
    showEditorMessage(local, false);
    return false;
  }
  try {
    await api("/system/response/preview", {
      method: "POST",
      body: JSON.stringify({ content: document.getElementById("api-body").value })
    });
    if (seq !== previewSeq) return false;
    showEditorMessage("规则校验通过", true);
    const status = document.getElementById("editor-status");
    if (status) status.textContent = "规则校验通过。";
    await previewResponse(true);
    return true;
  } catch (e) {
    if (seq !== previewSeq) return false;
    showEditorMessage(editorBodyMessage(e.message), false);
    return false;
  }
}

function editorBodyMessage(message) {
  const text = String(message || "");
  if (text.indexOf("自定义 JavaScript") >= 0 && text.indexOf("必须是 JSON") < 0) {
    return "不支持自定义 JavaScript，请使用 Mock.js 模板";
  }
  if (text.indexOf("必须是 JSON") >= 0 || text.indexOf("Mock.js") >= 0) {
    return "响应体必须是 JSON 或 Mock.js JSON 模板";
  }
  return text;
}

async function previewResponse(silent) {
  const box = document.getElementById("preview-result");
  const status = document.getElementById("editor-status");
  if (!box) return;
  const seq = ++previewSeq;
  const local = localRuleError();
  if (local) {
    box.textContent = local;
    if (status) status.textContent = local;
    if (!silent) showBanner(local, false);
    return;
  }
  box.textContent = "预览中...";
  try {
    const result = await api("/system/response/preview", {
      method: "POST",
      body: JSON.stringify({ content: document.getElementById("api-body").value })
    });
    if (seq !== previewSeq || !document.getElementById("preview-result")) return;
    const generated = result && result.content ? result.content : "";
    try {
      box.textContent = JSON.stringify(JSON.parse(generated), null, 2);
    } catch (e) {
      box.textContent = generated;
    }
    if (status) status.textContent = "预览已更新。静态 JSON 保持原样，Mock.js 模板会生成一组结果。";
  } catch (e) {
    if (seq !== previewSeq || !document.getElementById("preview-result")) return;
    const message = editorBodyMessage(e.message);
    box.textContent = message;
    if (status) status.textContent = message;
    if (!silent) showBanner(message, false);
  }
}

async function saveApiMeta() {
  try {
    await api("/system/urls/" + state.api.id, {
      method: "PUT",
      body: JSON.stringify({
        id: state.api.id,
        moduleId: state.project.id,
        name: document.getElementById("api-name").value,
        description: document.getElementById("api-desc").value,
        url: document.getElementById("api-path").value,
        responseType: state.api.responseType || 1,
        enabled: state.api.enabled
      })
    });
    showBanner("接口已保存", true);
    await openApi(state.api.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

function rulePayload() {
  const method = document.getElementById("api-method").value;
  return {
    urlId: state.api.id,
    name: document.getElementById("rule-name").value || (state.api.name + " " + method),
    httpMethod: method,
    httpStatus: Number(document.getElementById("api-status").value || 200),
    content: document.getElementById("api-body").value,
    enable: document.getElementById("rule-enable").checked ? 1 : 0,
    priority: Number(document.getElementById("rule-priority").value || 0),
    fallback: document.getElementById("rule-fallback").checked ? 1 : 0,
    matchRules: readConditions(),
    customHeader: readResponseHeaders(),
    description: document.getElementById("api-desc").value
  };
}

async function saveResponse() {
  if (!canEditProject(state.project)) {
    showBanner("当前权限只能查看，不能修改", false);
    return;
  }
  const ok = await validateRule();
  if (!ok) return;
  const payload = rulePayload();
  const existing = currentResponse();
  try {
    if (existing && String(existing.id) !== "draft") {
      payload.id = existing.id;
      await api("/system/response/" + existing.id, { method: "PUT", body: JSON.stringify(payload) });
      state.selectedRuleId = existing.id;
    } else {
      state.selectedRuleId = String(await api("/system/response", { method: "POST", body: JSON.stringify(payload) }));
    }
    showBanner("规则已保存，下一次 Mock 请求立即生效", true);
    await openApi(state.api.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

function addRule() {
  const method = document.getElementById("api-method") ? document.getElementById("api-method").value : "GET";
  state.responses = state.responses.filter((item) => String(item.id) !== "draft");
  state.responses.unshift({
    id: "draft",
    name: state.api.name + " 规则",
    httpMethod: method,
    httpStatus: 200,
    content: "{\n  \"ok\": true\n}",
    enable: 1,
    priority: 10,
    fallback: 0,
    matchRules: []
  });
  state.selectedRuleId = "draft";
  showBanner("已新增规则草稿。设置匹配条件后点保存规则，保存前不会影响 Mock 结果。", true);
  renderApiDetail();
}

async function deleteRule() {
  const response = currentResponse();
  if (!response) return;
  if (!confirm("删除当前规则？")) return;
  if (String(response.id) === "draft") {
    state.responses = state.responses.filter((item) => String(item.id) !== "draft");
    state.selectedRuleId = state.responses[0] ? state.responses[0].id : null;
    renderApiDetail();
    return;
  }
  try {
    await api("/system/response/" + response.id, { method: "DELETE" });
    state.selectedRuleId = null;
    await openApi(state.api.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

function decodeMatchedRule(value) {
  if (!value) return "";
  try { return decodeURIComponent(value); } catch (e) { return value; }
}

function formatResponseHeaders(headers) {
  const lines = [];
  headers.forEach((value, name) => {
    const shown = name.toLowerCase() === "x-mock-matched-rule" ? decodeMatchedRule(value) : value;
    lines.push(name + ": " + shown);
  });
  return lines.join("\n") || "无响应头";
}

function formatResponseBody(text) {
  try { return JSON.stringify(JSON.parse(text), null, 2); } catch (e) { return text; }
}

async function callMock() {
  const method = document.getElementById("api-method").value;
  let path = document.getElementById("api-path").value || state.api.url;
  view.querySelectorAll(".call-path").forEach((input) => {
    path = path.replace("{" + input.dataset.pathName + "}", encodeURIComponent(input.value || ""));
  });
  let url = mockUrl(state.project, path);
  const query = document.getElementById("call-query").value.trim();
  if (query) url += (url.indexOf("?") >= 0 ? "&" : "?") + query.replace(/^\?/, "");
  const result = document.getElementById("try-result");
  const statusBox = document.getElementById("try-status");
  const ruleBox = document.getElementById("try-rule");
  const headerBox = document.getElementById("try-headers");
  statusBox.textContent = "请求中...";
  ruleBox.textContent = "命中规则：—";
  headerBox.textContent = "请求中...";
  result.textContent = "请求中...";
  const headers = {};
  const headerName = document.getElementById("call-header-name").value.trim();
  if (headerName) headers[headerName] = document.getElementById("call-header-value").value;
  const body = document.getElementById("call-body").value;
  const options = { method: method, headers: headers };
  if (body && method !== "GET" && method !== "DELETE") {
    headers["Content-Type"] = "application/json";
    options.body = body;
  }
  try {
    const response = await fetch(url, options);
    const text = await response.text();
    const matched = decodeMatchedRule(response.headers.get("X-Mock-Matched-Rule"));
    statusBox.textContent = "状态码 " + response.status;
    ruleBox.textContent = "命中规则：" + (matched || "—");
    headerBox.textContent = formatResponseHeaders(response.headers);
    result.textContent = formatResponseBody(text);
  } catch (e) {
    statusBox.textContent = e.message;
    result.textContent = e.message;
  }
}

function openProjectDialog(project) {
  dialogTitle.textContent = project ? "编辑项目" : "新建项目";
  dialogFields.innerHTML =
    field("name", "名称", project ? project.name : "") +
    field("urlPrefix", "URL 前缀", project ? project.urlPrefix : "") +
    field("description", "描述", project ? (project.description || "") : "") +
    '<div class="field"><label>状态</label><select name="enabled"><option value="1"' + (!project || Number(project.enabled) === 1 ? " selected" : "") + '>启用</option><option value="0"' + (project && Number(project.enabled) !== 1 ? " selected" : "") + ">停用</option></select></div>";
  dialogForm.onsubmit = async (event) => {
    event.preventDefault();
    const data = formData();
    try {
      if (project) {
        await api("/system/modules/" + project.id, { method: "PUT", body: JSON.stringify(data) });
      } else {
        await api("/system/modules", { method: "POST", body: JSON.stringify(data) });
      }
      dialog.close();
      showBanner("项目已保存", true);
      await loadProjects();
    } catch (e) {
      showBanner(e.message, false);
    }
  };
  dialog.showModal();
}

function openApiDialog(item) {
  dialogTitle.textContent = item ? "编辑接口" : "新建接口";
  dialogFields.innerHTML =
    field("name", "名称", item ? item.name : "") +
    field("url", "路径", item ? item.url : "/hello") +
    field("description", "描述", item ? (item.description || "") : "") +
    (item ? "" : '<div class="field"><label>方法</label><select name="httpMethod"><option>GET</option><option>POST</option><option>PUT</option><option>DELETE</option><option>PATCH</option></select></div>' +
      '<div class="field"><label>初始响应体</label><textarea name="content">{\n  "message": "hello"\n}</textarea></div>');
  dialogForm.onsubmit = async (event) => {
    event.preventDefault();
    const data = formData();
    try {
      if (item) {
        await api("/system/urls/" + item.id, {
          method: "PUT",
          body: JSON.stringify({
            id: item.id,
            moduleId: state.project.id,
            name: data.name,
            url: data.url,
            description: data.description,
            responseType: item.responseType || 1,
            enabled: item.enabled
          })
        });
      } else {
        const id = String(await api("/system/urls", {
          method: "POST",
          body: JSON.stringify({
            moduleId: state.project.id,
            name: data.name,
            url: data.url,
            description: data.description,
            responseType: 1,
            enabled: 1
          })
        }));
        await api("/system/response", {
          method: "POST",
          body: JSON.stringify({
            urlId: id,
            name: data.name + " " + data.httpMethod,
            httpMethod: data.httpMethod,
            httpStatus: 200,
            content: data.content,
            enable: 1,
            priority: 0,
            fallback: 0,
            matchRules: []
          })
        });
      }
      dialog.close();
      showBanner("接口已保存", true);
      await openProject(state.project.id);
    } catch (e) {
      showBanner(e.message, false);
    }
  };
  dialog.showModal();
}

async function toggleProject(id) {
  const project = state.projects.find((item) => String(item.id) === String(id));
  const enabled = Number(project.enabled) === 1 ? 0 : 1;
  try {
    await api("/system/modules/" + id + "/enabled", { method: "PUT", body: JSON.stringify({ enabled: enabled }) });
    await loadProjects();
  } catch (e) {
    showBanner(e.message, false);
  }
}

async function deleteProject(id) {
  if (!confirm("删除这个项目及其接口？")) return;
  try {
    await api("/system/modules/" + id, { method: "DELETE" });
    await loadProjects();
  } catch (e) {
    showBanner(e.message, false);
  }
}

async function toggleApi(id) {
  const item = state.apis.find((apiItem) => String(apiItem.id) === String(id));
  const enabled = Number(item.enabled) === 1 ? 0 : 1;
  try {
    await api("/system/urls/" + id + "/enabled", { method: "PUT", body: JSON.stringify({ enabled: enabled }) });
    await openProject(state.project.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

async function copyApi(id) {
  try {
    await api("/system/urls/" + id + "/copy", { method: "POST" });
    await openProject(state.project.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

async function deleteApi(id) {
  if (!confirm("删除这个接口？")) return;
  try {
    await api("/system/urls/" + id, { method: "DELETE" });
    await openProject(state.project.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

function field(name, label, value) {
  return '<div class="field"><label>' + label + '</label><input name="' + name + '" value="' + escapeAttr(value || "") + '"/></div>';
}

function formData() {
  const data = {};
  new FormData(dialogForm).forEach((value, key) => { data[key] = value; });
  if (data.enabled != null) data.enabled = Number(data.enabled);
  return data;
}

function escapeHtml(value) {
  return String(value == null ? "" : value)
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;");
}

function escapeAttr(value) {
  return escapeHtml(value).replace(/"/g, "&quot;");
}

async function loadLogs() {
  state.project = null;
  state.api = null;
  document.getElementById("page-title").textContent = "请求记录";
  document.getElementById("page-desc").textContent = "最近进入 Mock 处理的请求，包括未命中和已停用的接口。";
  primaryAction.textContent = "刷新";
  primaryAction.classList.remove("hidden");
  primaryAction.onclick = () => loadLogs().catch((e) => showBanner(e.message, false));
  const page = await api("/system/url/log?current=1&size=50");
  const records = (page && page.records) || [];
  if (!records.length) {
    view.innerHTML = '<div class="card"><p style="padding:18px" class="muted">还没有请求记录。</p></div>';
    return;
  }
  const rows = records.map((item) => {
    const rule = item.matchedRule ? escapeHtml(item.matchedRule) : "—";
    const duration = item.durationMs == null ? "—" : escapeHtml(item.durationMs) + " ms";
    const note = item.remark ? '<div class="hint">' + escapeHtml(item.remark) + "</div>" : "";
    return "<tr>" +
      "<td>" + escapeHtml(item.createTime || "") + "</td>" +
      "<td><code>" + escapeHtml(item.requestUrl || "") + "</code>" + note + "</td>" +
      "<td>" + escapeHtml(item.requestMethod || "") + "</td>" +
      "<td>" + rule + "</td>" +
      "<td>" + escapeHtml(item.responseStatus == null ? "" : item.responseStatus) + "</td>" +
      "<td>" + duration + "</td>" +
    "</tr>";
  }).join("");
  view.innerHTML = '<div class="card"><table><thead><tr><th>时间</th><th>路径</th><th>方法</th><th>命中规则</th><th>状态码</th><th>耗时</th></tr></thead><tbody>' +
    rows + "</tbody></table></div>";
}

document.querySelectorAll(".nav").forEach((btn) => {
  btn.onclick = () => {
    document.querySelectorAll(".nav").forEach((item) => item.classList.toggle("active", item === btn));
    showBanner("", true);
    if (btn.dataset.view === "logs") {
      loadLogs().catch((e) => showBanner(e.message, false));
    } else if (btn.dataset.view === "debugger") {
      renderDebugger();
    } else if (btn.dataset.view === "users") {
      loadUsers().catch((e) => showBanner(e.message, false));
    } else {
      loadProjects().catch((e) => showBanner(e.message, false));
    }
  };
});

function renderDebugger() {
  state.project = null;
  state.api = null;
  document.getElementById("page-title").textContent = "HTTP 调试";
  document.getElementById("page-desc").textContent = "向 Mock 地址发送请求，查看状态码、响应头、响应体和命中规则。";
  primaryAction.textContent = "发送";
  primaryAction.classList.remove("hidden");
  primaryAction.onclick = sendDebugRequest;
  view.innerHTML = '<div class="panel">' +
    '<div class="card stack" style="padding:16px">' +
      '<div class="debug-grid">' +
        '<div class="field"><label>方法</label><select id="debug-method"><option>GET</option><option>POST</option><option>PUT</option><option>PATCH</option><option>DELETE</option></select></div>' +
        '<div class="field"><label>URL</label><input id="debug-url" value="/mock/orders/ui-match-2"/></div>' +
      "</div>" +
      '<div class="field"><label>Query，例如 type=browser2</label><input id="debug-query"/></div>' +
      '<div class="field"><label>请求头</label><div id="debug-header-list">' + debugHeaderRow() + "</div>" +
        '<button class="btn" id="add-debug-header" type="button">添加请求头</button></div>' +
      '<div class="field"><label>请求体</label><textarea id="debug-body"></textarea></div>' +
      '<button class="btn primary" id="debug-send">发送请求</button>' +
    "</div>" +
    '<div class="card stack" style="padding:16px">' +
      "<h3 style=\"margin:0\">响应</h3>" +
      '<div id="debug-status" class="hint">尚未发送</div>' +
      '<div id="debug-rule" class="hint">命中规则：—</div>' +
      '<div class="field"><label>响应头</label><pre id="debug-headers" class="try-box">尚未发送</pre></div>' +
      '<div class="field"><label>响应体</label><pre id="debug-body-result" class="try-box">尚未发送</pre></div>' +
    "</div>" +
  "</div>";
  document.getElementById("debug-send").onclick = sendDebugRequest;
  document.getElementById("add-debug-header").onclick = () => {
    document.getElementById("debug-header-list").insertAdjacentHTML("beforeend", debugHeaderRow());
  };
}

function debugHeaderRow() {
  return '<div class="header-row debug-header-row">' +
    '<input class="debug-header-name" placeholder="Header 名"/>' +
    '<input class="debug-header-value" placeholder="Header 值"/>' +
    '<span></span>' +
  "</div>";
}

async function sendDebugRequest() {
  const method = document.getElementById("debug-method").value;
  let url = document.getElementById("debug-url").value.trim();
  const query = document.getElementById("debug-query").value.trim().replace(/^\?/, "");
  if (query) url += (url.indexOf("?") >= 0 ? "&" : "?") + query;
  const headers = {};
  document.querySelectorAll(".debug-header-row").forEach((row) => {
    const name = row.querySelector(".debug-header-name").value.trim();
    if (name) headers[name] = row.querySelector(".debug-header-value").value;
  });
  const body = document.getElementById("debug-body").value;
  const options = { method: method, headers: headers };
  if (body && method !== "GET" && method !== "HEAD") {
    if (!headers["Content-Type"]) headers["Content-Type"] = "application/json";
    options.body = body;
  }
  document.getElementById("debug-status").textContent = "请求中...";
  try {
    const response = await fetch(url, options);
    const text = await response.text();
    const matched = decodeMatchedRule(response.headers.get("X-Mock-Matched-Rule"));
    document.getElementById("debug-status").textContent = "状态码 " + response.status;
    document.getElementById("debug-rule").textContent = "命中规则：" + (matched || "—");
    document.getElementById("debug-headers").textContent = formatResponseHeaders(response.headers);
    document.getElementById("debug-body-result").textContent = formatResponseBody(text);
  } catch (e) {
    document.getElementById("debug-status").textContent = e.message;
  }
}

async function loadUsers() {
  if (!isAdmin()) {
    showBanner("只有管理员可以管理用户", false);
    return;
  }
  state.project = null;
  state.api = null;
  document.getElementById("page-title").textContent = "用户";
  document.getElementById("page-desc").textContent = "管理员可以查看用户，并创建普通用户。新建用户默认看不到任何项目。";
  primaryAction.textContent = "刷新";
  primaryAction.classList.remove("hidden");
  primaryAction.onclick = () => loadUsers().catch((e) => showBanner(e.message, false));
  const users = await api("/system/users");
  const rows = (users || []).map((user) => {
    const role = user.role === "admin" ? "管理员" : "普通用户";
    return "<tr><td>" + escapeHtml(user.username || "") + "</td><td>" + escapeHtml(user.displayName || "") + "</td><td>" + role + "</td></tr>";
  }).join("");
  view.innerHTML = '<div class="card"><table><thead><tr><th>用户名</th><th>显示名</th><th>角色</th></tr></thead><tbody>' +
    (rows || '<tr><td colspan="3" class="muted">还没有用户。</td></tr>') +
    "</tbody></table></div>" +
    '<div class="card stack" style="padding:16px;margin-top:16px">' +
      "<h3 style=\"margin:0\">新建普通用户</h3>" +
      '<div class="field"><label>用户名</label><input id="new-username" autocomplete="off"/></div>' +
      '<div class="field"><label>密码</label><input id="new-password" type="password" autocomplete="new-password"/></div>' +
      '<button class="btn primary" id="create-user" type="button">创建用户</button>' +
    "</div>";
  document.getElementById("create-user").onclick = async () => {
    const username = document.getElementById("new-username").value.trim();
    const password = document.getElementById("new-password").value;
    try {
      await api("/system/users", {
        method: "POST",
        body: JSON.stringify({ username: username, password: password })
      });
      showBanner("普通用户已创建", true);
      await loadUsers();
    } catch (e) {
      showBanner(e.message, false);
    }
  };
}

async function loadMembers() {
  const list = document.getElementById("member-list");
  if (!list || !state.project) return;
  const members = await api("/system/modules/" + state.project.id + "/members");
  if (!members.length) {
    list.innerHTML = '<p class="hint">还没有普通成员。管理员本身可以管理全部项目。</p>';
  } else {
    list.innerHTML = members.map((member) => {
      return '<div class="member-row">' +
        "<span>" + escapeHtml(member.username || "") + " · " + escapeHtml(member.displayName || "") + "</span>" +
        '<select data-member-permission="' + escapeAttr(member.userId) + '">' +
          '<option value="view"' + (member.permission === "view" ? " selected" : "") + ">查看</option>" +
          '<option value="edit"' + (member.permission === "edit" ? " selected" : "") + ">编辑</option>" +
        "</select>" +
        '<button class="btn" type="button" data-save-member="' + escapeAttr(member.userId) + '">保存权限</button>' +
        '<button class="btn danger" type="button" data-remove-member="' + escapeAttr(member.userId) + '">移除</button>' +
      "</div>";
    }).join("");
  }
  document.getElementById("add-member").onclick = async () => {
    try {
      await api("/system/modules/" + state.project.id + "/members", {
        method: "POST",
        body: JSON.stringify({
          username: document.getElementById("member-username").value,
          permission: document.getElementById("member-permission").value
        })
      });
      showBanner("成员已保存", true);
      await loadMembers();
    } catch (e) {
      showBanner(e.message, false);
    }
  };
  list.querySelectorAll("[data-save-member]").forEach((btn) => btn.onclick = async () => {
    const userId = btn.dataset.saveMember;
    const permission = list.querySelector('[data-member-permission="' + userId + '"]').value;
    try {
      await api("/system/modules/" + state.project.id + "/members/" + userId, {
        method: "PUT",
        body: JSON.stringify({ permission: permission })
      });
      showBanner("成员权限已更新", true);
      await loadMembers();
    } catch (e) {
      showBanner(e.message, false);
    }
  });
  list.querySelectorAll("[data-remove-member]").forEach((btn) => btn.onclick = async () => {
    try {
      await api("/system/modules/" + state.project.id + "/members/" + btn.dataset.removeMember, { method: "DELETE" });
      showBanner("成员已移除", true);
      await loadMembers();
    } catch (e) {
      showBanner(e.message, false);
    }
  });
}

async function boot() {
  document.getElementById("login-form").onsubmit = async (event) => {
    event.preventDefault();
    try {
      const user = await api("/auth/login", {
        method: "POST",
        body: JSON.stringify({
          username: document.getElementById("login-username").value,
          password: document.getElementById("login-password").value
        })
      });
      state.token = user.token;
      state.user = user;
      localStorage.setItem("mockToken", state.token);
      document.getElementById("login-password").value = "";
      showApp();
      await loadProjects();
    } catch (e) {
      showLogin(e.message);
    }
  };
  document.getElementById("logout-action").onclick = async () => {
    try { await api("/auth/logout", { method: "POST" }); } catch (e) { /* already logged out */ }
    showLogin("");
  };
  if (!state.token) {
    showLogin("");
    return;
  }
  try {
    state.user = await api("/user/info");
    showApp();
    await loadProjects();
  } catch (e) {
    showLogin("");
  }
}

document.getElementById("dialog-cancel").onclick = () => dialog.close();
boot();
