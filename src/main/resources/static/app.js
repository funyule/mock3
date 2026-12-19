const state = {
  projects: [],
  project: null,
  apis: [],
  api: null,
  responses: []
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

async function api(path, options) {
  const response = await fetch(path, Object.assign({
    headers: { "Content-Type": "application/json" }
  }, options || {}));
  const text = await response.text();
  let body = null;
  try { body = text ? JSON.parse(text) : null; } catch (e) { body = { msg: text }; }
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
        "<button class=\"btn\" data-edit=\"" + id + "\">编辑</button>" +
        "<button class=\"btn\" data-toggle=\"" + id + "\">" + (Number(project.enabled) === 1 ? "停用" : "启用") + "</button>" +
        "<button class=\"btn danger\" data-del=\"" + id + "\">删除</button>" +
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
  primaryAction.onclick = () => openApiDialog();

  const rows = state.apis.map((item) => {
    return "<tr>" +
      "<td><button class=\"btn\" data-open=\"" + item.id + "\">" + escapeHtml(item.name) + "</button></td>" +
      "<td><code>" + escapeHtml(item.url) + "</code></td>" +
      "<td>" + escapeHtml(item.description || "") + "</td>" +
      "<td>" + enabledPill(item.enabled) + "</td>" +
      "<td class=\"row-actions\">" +
        "<button class=\"btn\" data-edit=\"" + item.id + "\">编辑</button>" +
        "<button class=\"btn\" data-copy=\"" + item.id + "\">复制</button>" +
        "<button class=\"btn\" data-toggle=\"" + item.id + "\">" + (Number(item.enabled) === 1 ? "停用" : "启用") + "</button>" +
        "<button class=\"btn danger\" data-del=\"" + item.id + "\">删除</button>" +
      "</td></tr>";
  }).join("");

  view.innerHTML = '<div class="crumb"><button id="back-projects">返回项目</button></div>' +
    '<div class="card"><table><thead><tr><th>接口</th><th>路径</th><th>描述</th><th>状态</th><th>操作</th></tr></thead><tbody>' +
    (rows || '<tr><td colspan="5" class="muted">这个项目还没有接口。</td></tr>') +
    "</tbody></table></div>";

  document.getElementById("back-projects").onclick = loadProjects;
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
  const page = await api("/system/response?current=1&size=50&urlId=" + encodeURIComponent(id));
  state.responses = (page && page.records) || [];
  renderApiDetail();
}

function currentResponse() {
  return state.responses.find((item) => Number(item.enable) === 1) || state.responses[0] || null;
}

function renderApiDetail() {
  const project = state.project;
  const item = state.api;
  const response = currentResponse();
  const method = response ? response.httpMethod : "GET";
  const status = response ? response.httpStatus : 200;
  const content = response ? (response.content || "") : "{\n  \"ok\": true\n}";
  const url = mockUrl(project, item.url);

  document.getElementById("page-title").textContent = item.name;
  document.getElementById("page-desc").textContent = url;
  primaryAction.textContent = "保存响应";
  primaryAction.onclick = saveResponse;

  view.innerHTML = '<div class="crumb"><button id="back-apis">返回接口列表</button></div>' +
    '<div class="panel">' +
      '<div class="card stack" style="padding:16px">' +
        '<div class="field"><label>名称</label><input id="api-name" value="' + escapeAttr(item.name) + '"/></div>' +
        '<div class="field"><label>描述</label><input id="api-desc" value="' + escapeAttr(item.description || "") + '"/></div>' +
        '<div class="field"><label>路径</label><input id="api-path" value="' + escapeAttr(item.url) + '"/></div>' +
        '<div class="field"><label>方法</label><select id="api-method">' +
          ["GET", "POST", "PUT", "DELETE", "PATCH"].map((m) => '<option' + (m === method ? " selected" : "") + ">" + m + "</option>").join("") +
        "</select></div>" +
        '<div class="field"><label>状态码</label><input id="api-status" type="number" value="' + escapeAttr(status) + '"/></div>' +
        '<div class="field"><label>响应体（静态 JSON 或 Mock.js 模板）</label><textarea id="api-body">' + escapeHtml(content) + "</textarea></div>" +
        '<div class="row-actions">' +
          '<button class="btn" id="save-api">保存接口</button>' +
          '<button class="btn" id="preview-response">预览模板</button>' +
          '<button class="btn" id="enable-response">启用当前响应</button>' +
        "</div>" +
        '<div id="preview-result" class="try-box">尚未预览</div>' +
        '<p class="hint">支持 @name、@email、@id、@datetime、数组和嵌套对象。自定义 JavaScript 会被拒绝。保存后下一次 Mock 请求立即生效。</p>' +
      "</div>" +
      '<div class="card stack" style="padding:16px">' +
        "<h3 style=\"margin:0\">调用 Mock</h3>" +
        '<p class="hint">' + escapeHtml(method + " " + url) + "</p>" +
        '<button class="btn primary" id="call-mock">发送请求</button>' +
        '<div id="try-result" class="try-box">尚未调用</div>' +
      "</div>" +
    "</div>";

  document.getElementById("back-apis").onclick = () => openProject(project.id);
  document.getElementById("save-api").onclick = saveApiMeta;
  document.getElementById("preview-response").onclick = previewResponse;
  document.getElementById("enable-response").onclick = enableCurrentResponse;
  document.getElementById("call-mock").onclick = callMock;
}

async function previewResponse() {
  const box = document.getElementById("preview-result");
  box.textContent = "预览中...";
  try {
    const result = await api("/system/response/preview", {
      method: "POST",
      body: JSON.stringify({ content: document.getElementById("api-body").value })
    });
    const generated = result && result.content ? result.content : "";
    try {
      box.textContent = JSON.stringify(JSON.parse(generated), null, 2);
    } catch (e) {
      box.textContent = generated;
    }
  } catch (e) {
    box.textContent = e.message;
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

async function saveResponse() {
  const method = document.getElementById("api-method").value;
  const payload = {
    urlId: state.api.id,
    name: state.api.name + " " + method,
    httpMethod: method,
    httpStatus: Number(document.getElementById("api-status").value || 200),
    content: document.getElementById("api-body").value,
    enable: 1,
    description: document.getElementById("api-desc").value
  };
  try {
    const existing = state.responses.find((item) => item.httpMethod === method);
    if (existing) {
      payload.id = existing.id;
      await api("/system/response/" + existing.id, { method: "PUT", body: JSON.stringify(payload) });
    } else {
      await api("/system/response", { method: "POST", body: JSON.stringify(payload) });
    }
    showBanner("响应已保存并启用", true);
    await openApi(state.api.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

async function enableCurrentResponse() {
  const response = currentResponse();
  if (!response) {
    showBanner("请先保存一份响应", false);
    return;
  }
  try {
    await api("/system/response/" + response.id, {
      method: "PUT",
      body: JSON.stringify({
        id: response.id,
        urlId: state.api.id,
        name: response.name,
        httpMethod: document.getElementById("api-method").value,
        httpStatus: Number(document.getElementById("api-status").value || 200),
        content: document.getElementById("api-body").value,
        enable: 1
      })
    });
    showBanner("响应已启用", true);
    await openApi(state.api.id);
  } catch (e) {
    showBanner(e.message, false);
  }
}

async function callMock() {
  const method = document.getElementById("api-method").value;
  const url = mockUrl(state.project, document.getElementById("api-path").value || state.api.url);
  const result = document.getElementById("try-result");
  result.textContent = "请求中...";
  try {
    const response = await fetch(url, { method: method });
    const text = await response.text();
    result.textContent = "HTTP " + response.status + "\n" + text;
  } catch (e) {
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
            enable: 1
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

document.getElementById("dialog-cancel").onclick = () => dialog.close();
loadProjects().catch((e) => showBanner(e.message, false));
