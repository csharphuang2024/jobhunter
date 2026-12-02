(function () {
  var res = { items: [], blocked: false, title: (document.title || ''), host: (location.hostname || '') };
  var SAL = /(\d{1,2}(?:\.\d)?\s*[-~—–至]\s*\d{1,2}(?:\.\d)?\s*[kK千万](?:\s*[·xX*]\s*\d+\s*薪)?|\d{1,2}(?:\.\d)?\s*[kK](?:\s*[·xX*]\s*\d+\s*薪)?|\d{3,6}\s*元(?:\s*\/?\s*(?:天|月|时|年))?|面议|薪资面议|日结|月结)/;
  var BAD_TITLE = /(许可证|营业执照|意见反馈|隐私|用户协议|客服|举报|投诉|关于我们|联系我们|筛选|排序|区域|类别|薪资待遇|查看更多|加载更多|上一页|下一页|热门|猜你喜欢|登录|注册|首页|招聘信息发布|Copyright|©|求职保障|五险一金|包吃|包住|年底双薪|周末双休|公司规模|融资阶段|职位介绍|工商信息|经营状态)/i;
  var JOB_URL = /(job_detail|jobdetail|\/job\/|\/jobs\/|\/jobs\?|\/position|\/zhaopin|\/zhiwei|\/rc\/|\/zp\/|\.shtml)/i;
  var CITY = /(北京|上海|广州|深圳|杭州|成都|南京|武汉|西安|苏州|天津|重庆|长沙|郑州|合肥|厦门|青岛|大连|济南|福州|东莞|佛山|宁波|无锡|珠海|沈阳|哈尔滨|昆明|南昌|贵阳|南宁|石家庄|太原|兰州|乌鲁木齐|海口|长春|温州|泉州|常州|南通|徐州|烟台|嘉兴|绍兴|台州|金华|中山|惠州|汕头|珠海|香港)/;
  var EXPEDU = /(经验|应届|在校|实习生?|\d+\s*[-~]\s*\d+\s*年|\d+\s*年|本科|大专|硕士|博士|中专|高中|学历|不限)/;

  function txt(el) {
    if (!el) return '';
    return ((el.innerText || el.textContent || '') + '').replace(/[\u00a0]/g, ' ').replace(/[ \t]+/g, ' ').replace(/\n{2,}/g, '\n').trim();
  }
  function oneLine(el) { return txt(el).replace(/\n/g, ' '); }
  function abs(u) { try { return new URL(u, location.href).href; } catch (e) { return ''; } }
  function pick(root, sels) {
    for (var i = 0; i < sels.length; i++) {
      var el = root.querySelector(sels[i]);
      var v = oneLine(el);
      if (v && v.length <= 80) return v;
    }
    return '';
  }
  function bad(u) { return !/^https?:/i.test(u); }
  function cleanTitle(el) {
    if (!el) return '';
    var t = (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();
    var attr = '';
    try { attr = (el.getAttribute('title') || el.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim(); } catch (e) {}
    if (attr && (t.indexOf('…') >= 0 || t.indexOf('...') >= 0 || attr.length > t.length + 3)) t = attr;
    return t.replace(/[.…·\s]+$/, '').slice(0, 60);
  }
  function pickTitle(root, sels) {
    for (var i = 0; i < sels.length; i++) {
      var el = root.querySelector(sels[i]);
      var v = cleanTitle(el);
      if (v && v.length <= 70 && !SAL.test(v)) return v;
    }
    return '';
  }

  var SITES = {
    'zhipin.com': {
      card: '.job-card-wrapper, .job-card-box, li.job-card-wrapper, .job-list-box > li',
      title: ['.job-name', '.job-title', '.name', 'span.job-name'],
      salary: ['.salary', '.job-salary', '.red'],
      company: ['.company-name', '.company-info .name', '.boss-name'],
      area: ['.job-area', '.job-area-wrapper', '.city'],
      link: ['a[href*="job_detail"]', 'a[href*="/job_detail/"]']
    },
    'lagou.com': {
      card: '.item__10RTO, .position__, .list__YibNq > div, .jobs-list > li, [class*="position"]',
      title: ['.position__name__, .position-name, .name, [class*="name"]'],
      salary: ['.money, .salary, [class*="salary"]'],
      company: ['.company__2Es_, .company-name, [class*="company"]'],
      area: ['.position__address, .address, [class*="address"]'],
      link: ['a[href*="position"], a[href*="/jobs/"]']
    },
    'zhaopin.com': {
      card: '.position-card, .joblist-box__item, [class*="position-card"]',
      title: ['.position-card__job-title', '.iteminfo__line1__jobname', '[class*="job-title"]'],
      salary: ['.position-card__salary', '.iteminfo__line1__salary', '[class*="salary"]'],
      company: ['.position-card__company-name', '.companyinfo__name', '[class*="company-name"]'],
      area: ['.position-card__company-location', '.iteminfo__line2__jobdesc', '[class*="location"]'],
      link: ['a[href*="/position/"]', 'a[href*="jobs.zhaopin"]', 'a[href]']
    },
    '58.com': {
      card: '.job_item, li.job_item, [class*="job-item"], .list_wrap li, [class*="JobItem"]',
      title: ['.job_name', '.job-name', '[class*="job-name"]', 'h3'],
      salary: ['.job_salary', '.salary', '[class*="salary"]'],
      company: ['.comp_name', '.company', '[class*="comp"]'],
      area: ['.job_city', '.city', '[class*="loc"]'],
      link: ['a[href*="job"], a[href*="zhuanchang"]']
    },
    '51job.com': {
      card: '.joblist-item, .j_joblist, [class*="joblist"], .e > div, [class*="job-item"]',
      title: ['.joblist-item-jobname', '.joblist-item__name', '[class*="jobname"]'],
      salary: ['.joblist-item-salary', '[class*="salary"]'],
      company: ['.joblist-item-company', '[class*="company"]'],
      area: ['.joblist-item-area', '[class*="area"]'],
      link: ['a[href*="jobDetail"], a[href*="/job/"], a[href]']
    },
    'weixin.qq.com': { article: true }
  };

  function siteCfg() {
    var h = (location.hostname || '').toLowerCase();
    var keys = Object.keys(SITES);
    for (var i = 0; i < keys.length; i++) if (h.indexOf(keys[i]) >= 0) return SITES[keys[i]];
    return null;
  }

  function makeItem(card, cfg, explicitLink) {
    var text = txt(card);
    if (!text || text.length < 4) return null;
    var lines = text.split('\n').map(function (s) { return s.trim(); }).filter(function (s) { return s && s.length <= 60; });
    var title = cfg ? pickTitle(card, cfg.title || []) : '';
    if (!title) {
      title = pickTitle(card, ['[class*="job-title"]', '[class*="jobname"]', '[class*="job-name"]', '[class*="title"]', 'h2', 'h3', 'a', 'strong']);
    }
    if (!title || SAL.test(title)) {
      for (var i = 0; i < lines.length; i++) {
        var cand = lines[i].replace(/[.…·]+$/, '').trim();
        if (!SAL.test(cand) && cand.length >= 3 && cand.length <= 40) { title = cand; break; }
      }
    }
    var sm = text.match(SAL);
    var salary = sm ? sm[0].replace(/\s+/g, '') : '';
    var company = cfg ? pick(card, cfg.company || []) : '';
    if (!company) {
      for (var j = 0; j < lines.length; j++) {
        var L = lines[j];
        if (L === title || L.indexOf(salary) === 0) continue;
        if (/(公司|集团|科技|有限|证券|银行|医院|学校|事务所|工作室|中心|研究院|股份|电子|信息|网络|教育|传媒|物流|贸易|连锁)/.test(L) && L.length <= 26 && !SAL.test(L)) { company = L; break; }
      }
    }
    var area = cfg ? pick(card, cfg.area || []) : '';
    if (!area) { var cm = text.match(CITY); area = cm ? cm[0] : ''; }
    var exp = '', edu = '';
    for (var k = 0; k < lines.length; k++) {
      var s = lines[k];
      if (!exp && EXPEDU.test(s) && /(经验|应届|在校|实习|\d+\s*[-~]\s*\d+\s*年|\d+\s*年)/.test(s) && s.length <= 20) exp = s;
      if (!edu && /(本科|大专|硕士|博士|中专|高中|学历|不限)/.test(s) && s.length <= 20) { edu = s; }
    }
    var url = explicitLink || '';
    if (!url && cfg) {
      for (var n = 0; n < (cfg.link || []).length; n++) {
        var a = card.querySelector(cfg.link[n]);
        if (a) { url = abs(a.getAttribute('href') || a.href || ''); if (url) break; }
      }
    }
    if (!url) {
      var aa = card.querySelector('a[href]');
      if (aa) url = abs(aa.getAttribute('href') || '');
    }
    if (!url || bad(url)) return null;
    if (!title) return null;
    if (BAD_TITLE.test(title)) return null;
    if (!JOB_URL.test(url)) return null;
    if (title.length < 4) return null;
    if (/^(面议|日结|月结|不限|全部|推荐|最新)$/.test(title)) return null;
    return {
      t: title.replace(/\s+/g, ' ').slice(0, 60),
      s: salary, c: company.slice(0, 40), l: area.slice(0, 20),
      e: exp.slice(0, 20), ed: edu.slice(0, 12),
      u: url, sn: text.replace(/\s+/g, ' ').slice(0, 110)
    };
  }

  function dedupe(items) {
    var seen = {}, out = [];
    for (var i = 0; i < items.length; i++) {
      var it = items[i]; if (!it) continue;
      var k = (it.t + '|' + it.c).replace(/\s/g, '');
      if (seen[k]) continue;
      seen[k] = 1; out.push(it);
      if (out.length >= 150) break;
    }
    return out;
  }

  // ---- 1. known site cards
  var cfg = siteCfg();
  var items = [];
  var bodyText = txt(document.body).slice(0, 200000);

  if (cfg && !cfg.article) {
    var cards = [];
    try { cards = [].slice.call(document.querySelectorAll(cfg.card)); } catch (e) { cards = []; }
    // some sites duplicate: keep the largest set of unique nodes
    for (var ci = 0; ci < cards.length; ci++) {
      var it = makeItem(cards[ci], cfg, '');
      if (it) items.push(it);
    }
  }

  // ---- 2. salary-anchored generic cards
  if (items.length < 3) {
    var salaryNodes = [], all = document.querySelectorAll('div,li,section,article,a,p,span');
    for (var k = 0; k < all.length && salaryNodes.length < 400; k++) {
      var el = all[k]; var tx = txt(el);
      if (!tx || tx.length < 4 || tx.length > 400) continue;
      var m = tx.match(SAL);
      if (!m) continue;
      if (m[0].length < 2) continue;
      salaryNodes.push(el);
    }
    for (var si = 0; si < salaryNodes.length; si++) {
      var cardEl = salaryNodes[si], guard = 0;
      while (cardEl && guard < 5) {
        var ct = txt(cardEl);
        if (ct.length >= 40 && ct.length <= 500 && (cardEl.querySelector('a[href]') || cardEl.tagName === 'LI')) break;
        cardEl = cardEl.parentElement; guard++;
      }
      if (!cardEl) continue;
      var it2 = makeItem(cardEl, cfg, '');
      if (it2) items.push(it2);
    }
  }

  // ---- 3. anchor fallback
  if (items.length < 2) {
    var anchors = document.querySelectorAll('a[href]');
    for (var ai = 0; ai < anchors.length && items.length < 40; ai++) {
      var a2 = anchors[ai], h = a2.getAttribute('href') || '';
      if (!/job|position|career|zhaopin|zhipin|lagou|recruit|zhiwei|gongzuo/i.test(h)) continue;
      var at = oneLine(a2);
      if (at.length < 4 || at.length > 120) continue;
      var card2 = a2.closest('li,article,[class*="card"],[class*="item"],[class*="job"]') || a2.parentElement;
      var it3 = makeItem(card2 && card2 !== a2 ? card2 : a2, cfg, abs(h));
      if (it3) { if (!it3.t) it3.t = at; items.push(it3); }
    }
  }

  // ---- 4. WeChat article mode: 招聘推文里的岗位行
  if (cfg && cfg.article) {
    var artTitle = (document.querySelector('#activity-name') ? oneLine(document.querySelector('#activity-name')) : (document.title || ''));
    var acc = document.querySelector('#js_name') ? oneLine(document.querySelector('#js_name')) : '';
    var paras = document.querySelectorAll('#js_content p, #js_content li, #js_content section, #js_content td, article p');
    var hits = [], content = '';
    for (var pi = 0; pi < paras.length; pi++) {
      var pt = txt(paras[pi]); if (!pt || pt.length > 400) continue;
      content += pt + '\n';
      if (/(招聘|岗位|职位|薪资|待遇|五险一金|简历|投递|薪资\[\]|base|城市)/i.test(pt) && pt.length >= 8 && hits.length < 20) hits.push(pt);
    }
    var bodyAll = content || txt(document.body);
    if (hits.length) {
      var joined = hits.join(' | ').slice(0, 110);
      items.push({
        t: (artTitle || '公众号招聘').slice(0, 60),
        s: (bodyAll.match(SAL) || [''])[0].replace(/\s+/g, ''),
        c: acc.slice(0, 30), l: (bodyAll.match(CITY) || [''])[0],
        e: '', ed: '', u: location.href, sn: joined
      });
    }
  }

  // ---- blocked detection
  var blockedMark = /(验证码|安全验证|滑动验证|请完成验证|访问过于频繁|人机验证|geetest|captcha|业务安全|当前访问异常)/i;
  if (blockedMark.test(bodyText.slice(0, 4000)) || /验证|verify/i.test(document.title || '')) res.blocked = true;
  if (!items.length && /(登录后查看|请登录|扫码登录)/.test(bodyText.slice(0, 3000))) res.needLogin = true;

  res.items = dedupe(items);
  res.count = res.items.length;
  return JSON.stringify(res);
})();

/* 由宿主页内调用各站自己的搜索接口，带上页面 Cookie，拿到 JSON 文本 */
window.__dshStart = function (urls) {
  window.__dshState = { done: false, texts: [], err: null };
  if (!urls || !urls.length) { window.__dshState = { done: true, texts: [], err: "no-url" }; return "none"; }
  try {
    Promise.all(urls.map(function (u) {
      return fetch(u, { credentials: "include", headers: { "Accept": "application/json, text/plain, */*" }, cache: "no-store" })
        .then(function (r) { return r.text(); })
        .catch(function (e) { return "ERR:" + e; });
    })).then(function (ts) {
      window.__dshState = { done: true, texts: ts, err: null };
    }).catch(function (e) {
      window.__dshState = { done: true, texts: [], err: String(e) };
    });
  } catch (e) {
    window.__dshState = { done: true, texts: [], err: String(e) };
  }
  return "started";
};
