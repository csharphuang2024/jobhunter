(function () {
  var res = { items: [], blocked: false, title: (document.title || ''), host: (location.hostname || '') };
  var SAL = /(\d{1,2}(?:\.\d)?\s*[-~—至]\s*\d{1,2}(?:\.\d)?\s*[kK千万](?:\s*[·xX*]\s*\d+\s*薪)?|\d{1,2}(?:\.\d)?\s*[kK](?:\s*[·xX*]\s*\d+\s*薪)?|\d{3,6}\s*元(?:\s*\/?\s*(?:天|月|时|年))?|面议|日结|月结)/;
  var BAD = /(许可证|营业执照|意见反馈|隐私|用户协议|客服电话|举报|投诉|关于我们|联系我们|筛选|排序|区域|类别|查看更多|加载更多|上一页|下一页|登录|注册|首页|招聘信息发布|Copyright|©|求职保障)/i;
  var JOB_URL = /(job_detail|jobdetail|\/job\/|\/jobs\/|position|\/zhaopin|zhiwei|\/rc\/|\/zp\/|\/gongzuo\/|\.shtml|\/job\b)/i;
  var CITY = /(北京|上海|广州|深圳|杭州|成都|南京|武汉|西安|苏州|天津|重庆|长沙|郑州|合肥|厦门|青岛|大连|济南|福州|东莞|佛山|宁波|无锡|珠海|沈阳|哈尔滨|昆明|南昌|贵阳|南宁|石家庄|太原|兰州|乌鲁木齐|海口|长春|温州|泉州|常州|南通|徐州|烟台|嘉兴|绍兴|台州|金华|中山|惠州|汕头|香港)/;
  var EXPEDU = /(经验|应届|在校|实习生?|\d+\s*[-~]\s*\d+\s*年|\d+\s*年|本科|大专|硕士|博士|中专|高中|学历|不限)/;
  var BTN_RE = /^(立即沟通|打招呼|投递|立即投递|申请|查看|详情|收藏|分享|聊一聊|发送|联系|去看看|继续沟通|电话沟通)$/;
  var ROLE_WORD = /(工程师|开发|程序员|技师|专员|助理|经理|主管|顾问|运营|设计|分析|会计|护士|司机|保安|店员|客服|销售|文员|老师|医师|药师|编辑|策划|实习生|架构师|技术员|操作工|普工)/;

  function txt(el) {
    if (!el) return '';
    return ((el.innerText || el.textContent || '') + '')
      .replace(/\u00a0/g, ' ').replace(/[ \t]+/g, ' ')
      .replace(/\n{2,}/g, '\n').trim();
  }
  function oneLine(el) { return txt(el).replace(/\n/g, ' '); }
  function abs(u) { try { return new URL(u, location.href).href; } catch (e) { return ''; } }
  function pick(root, sels) {
    for (var i = 0; i < sels.length; i++) {
      var v = oneLine(root.querySelector(sels[i]));
      if (v && v.length <= 80) return v;
    }
    return '';
  }
  function clean(t) { return (t || '').replace(/[.…·\s]+$/, '').replace(/\s+/g, ' ').trim(); }

  var SITES = {
    'zhipin.com': {
      card: 'a[ka^="job_list"], .job-card-wrapper, .job-card-box, .job-card, li[class*="job-card"], [class*="job-card"]',
      title: ['.title-text', '.title .title-text', '.job-name', '.job-title'],
      salary: ['.salary', '.job-salary'],
      company: ['.company', '.company-name', '.company-info .name'],
      area: ['.workplace', '.job-area', '.job-area-wrapper'],
      link: ['a[href*="/job_detail/"]', 'a[href*="job_detail"]']
    },
    'lagou.com': {
      card: '[class*="position"], .item__10RTO, .list__YibNq > div, .jobs-list > li',
      title: ['[class*="position__name"], [class*="position-name"], .name'],
      salary: ['.money', '.salary', '[class*="salary"]'],
      company: ['[class*="company__"], [class*="company-name"]'],
      area: ['[class*="address"], [class*="position__address"]'],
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
      card: '.joblist-item, .j_joblist, [class*="joblist"], [class*="job-item"]',
      title: ['.joblist-item-jobname', '[class*="jobname"]'],
      salary: ['.joblist-item-salary', '[class*="salary"]'],
      company: ['.joblist-item-company', '[class*="company"]'],
      area: ['.joblist-item-area', '[class*="area"]'],
      link: ['a[href*="jobDetail"], a[href*="/job/"], a[href]']
    }
  };

  function cfgFor() {
    var h = (location.hostname || '').toLowerCase();
    var keys = Object.keys(SITES);
    for (var i = 0; i < keys.length; i++) if (h.indexOf(keys[i]) >= 0) return SITES[keys[i]];
    return null;
  }

  /** 从一个卡片节点抽岗位。薪资可缺省（移动端未登录时平台不显示薪资）。 */
  function build(card, linkEl, cfg) {
    if (!card) return null;
    var text = txt(card);
    if (!text || text.length < 6 || text.length > 1200) { D.r_text++; return null; }
    var lines = text.split('\n').map(function (s) { return s.trim(); }).filter(Boolean);
    // 卡片文字整块无换行时（BOSS 移动端），退化为叶子节点取行
    if (lines.length < 2) {
      var leaves = card.querySelectorAll("*");
      var ls = [];
      for (var lx = 0; lx < leaves.length && ls.length < 40; lx++) {
        var el2 = leaves[lx];
        if (el2.children && el2.children.length) continue;
        var t2 = clean(oneLine(el2));
        if (t2 && t2.length <= 60 && ls.indexOf(t2) < 0) ls.push(t2);
      }
      if (ls.length) lines = ls;
    }

    var title = cfg ? pick(card, cfg.title || []) : '';
    if (!title) title = pick(card, ['[class*="job-name"]', '[class*="job-title"]', '[class*="jobname"]', 'h2', 'h3', 'strong', 'a']);
    if (!title && linkEl) {
      var lt = clean(oneLine(linkEl));
      if (lt.length >= 3 && lt.length <= 40 && !BTN_RE.test(lt) && !SAL.test(lt)) title = lt;
    }
    // BOSS 这类站点类名是哈希的：取字号最大的叶子文本作为标题
    if (!title) {
      var cands = card.querySelectorAll("*");
      var bestT = "", bestSize = 0;
      for (var bi = 0; bi < cands.length && bi < 300; bi++) {
        var be = cands[bi];
        if (be.children && be.children.length) continue;
        var bt = clean(oneLine(be));
        if (bt.length < 3 || bt.length > 40) continue;
        if (CITY.test(bt) || SAL.test(bt) || BTN_RE.test(bt)) continue;
        var bfs = 0;
        try { bfs = parseFloat(getComputedStyle(be).fontSize) || 0; } catch (e) {}
        if (bfs > bestSize) { bestSize = bfs; bestT = bt; }
      }
      if (bestT) title = bestT;
    }
    if (!title) {
      for (var i = 0; i < lines.length; i++) {
        var cand = clean(lines[i]);
        if (cand.length >= 3 && cand.length <= 40 && !SAL.test(cand) && !CITY.test(cand) && !BTN_RE.test(cand) && !/^(经验|学历|薪资|规模|本科|大专|硕士)/.test(cand)) { title = cand; break; }
      }
    }
    title = clean(title).slice(0, 60);
    if (!title || title.length < 3) { D.r_title++; return null; }
    if (BAD.test(title)) { D.r_bad++; return null; }
    if (!ROLE_WORD.test(title) && !SAL.test(text)) { D.r_role++; return null; }

    var sm = text.match(SAL);
    var salary = sm ? sm[0].replace(/\s+/g, '') : '';

    var company = cfg ? pick(card, cfg.company || []) : '';
    if (!company) {
      for (var j = 0; j < lines.length; j++) {
        var L = lines[j];
        if (L === title || (salary && L.indexOf(salary) === 0)) continue;
        if (/(公司|集团|科技|有限|股份|工作室|事务所|研究院|医院|学校|银行|传媒|网络|信息|教育|物流|贸易|连锁|中心)/.test(L) && L.length <= 26 && !SAL.test(L)) { company = L; break; }
      }
    }

    var area = cfg ? pick(card, cfg.area || []) : '';
    if (!area) { var cm = text.match(CITY); area = cm ? cm[0] : ''; }

    var exp = '', edu = '';
    for (var k = 0; k < lines.length; k++) {
      var s = lines[k];
      if (!exp && EXPEDU.test(s) && s.length <= 20 && /(经验|应届|在校|实习|\d+\s*[-~]\s*\d+\s*年|\d+\s*年)/.test(s)) exp = s;
      if (!edu && /(本科|大专|硕士|博士|中专|高中|不限)/.test(s) && s.length <= 20) edu = s;
    }

    var url = '';
    if (linkEl) url = abs(linkEl.getAttribute('href') || linkEl.href || '');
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
    if (!/^https?:/i.test(url)) url = location.href;

    return {
      t: title, s: salary, c: clean(company).slice(0, 40), l: clean(area).slice(0, 20),
      e: clean(exp).slice(0, 20), ed: clean(edu).slice(0, 12), u: url,
      sn: text.replace(/\s+/g, ' ').slice(0, 140)
    };
  }

  function dedupe(arr) {
    var seen = {}, out = [];
    for (var i = 0; i < arr.length; i++) {
      var it = arr[i]; if (!it) continue;
      var k = (it.t + '|' + it.c).replace(/\s/g, '');
      if (seen[k]) continue;
      seen[k] = 1; out.push(it);
      if (out.length >= 150) break;
    }
    return out;
  }

  var items = [];
  // BOSS 移动端结构：a[ka^=job_list] > .title > .title-text
  (function () {
    if (!/zhipin\.com/.test(location.hostname || '')) return;
    var as = document.querySelectorAll('a[href*="/job_detail/"]');
    for (var i = 0; i < as.length; i++) {
      var a = as[i];
      var tt = a.querySelector('.title-text');
      if (!tt) continue;
      var sm = a.querySelector('.salary');
      var cp = a.querySelector('.company');
      var wp = a.querySelector('.workplace');
      var lb = a.querySelector('.labels');
      var t = clean(txt(tt));
      if (!t) continue;
      items.push({
        t: t.slice(0, 60),
        s: sm ? clean(txt(sm)) : '',
        c: cp ? clean(txt(cp)).slice(0, 40) : '',
        l: wp ? clean(txt(wp)).slice(0, 20) : '',
        e: '', ed: '',
        u: abs(a.getAttribute('href') || ''),
        sn: (lb ? clean(txt(lb)) : '').slice(0, 120)
      });
      if (items.length >= 60) break;
    }
  })();
  var D = { a_total: 0, a_nolink: 0, a_long: 0, a_nocard: 0, a_fail: 0, built: 0,
    r_text: 0, r_title: 0, r_bad: 0, r_role: 0, r_url: 0 };
  var cfg = cfgFor();
  var bodyText = txt(document.body).slice(0, 200000);

  // 1) 站点卡片
  if (cfg) {
    var cards = [];
    try { cards = [].slice.call(document.querySelectorAll(cfg.card)); } catch (e) {}
    for (var ci = 0; ci < cards.length; ci++) {
      var linkInCard = null;
      for (var li = 0; li < (cfg.link || []).length; li++) { linkInCard = cards[ci].querySelector(cfg.link[li]); if (linkInCard) break; }
      var it = build(cards[ci], linkInCard, cfg);
      if (it) items.push(it);
    }
  }

  // 2) 岗位链接兜底（BOSS 等 SPA 主要靠这个）
  if (items.length < 5) {
    var anchors = [].slice.call(document.querySelectorAll('a[href]'));
    for (var ai = 0; ai < anchors.length && items.length < 120; ai++) {
      var a = anchors[ai];
      D.a_total++;
      var href = (a.getAttribute('href') || a.href || '') + '';
      if (href.indexOf('javascript:') === 0) { D.a_nolink++; continue; }
      var looksJob = JOB_URL.test(href) || /job|position|zhaopin|zhiwei|gongzuo/i.test(href);
      if (!looksJob) { D.a_nolink++; continue; }
      var at = clean(oneLine(a));
      if (at.length > 200) { D.a_long++; continue; }
      // 从链接自身向上找：文本量 20~420 且能容纳标题/公司/城市的最小容器
      var card = a, best = null;
      for (var d = 0; d < 6 && card; d++) {
        var tl = txt(card).length;
        if (tl >= 20 && tl <= 420) { best = card; break; }
        if (tl > 420) break;
        card = card.parentElement;
      }
      if (!best) { D.a_nocard++; continue; }
      card = best;
      var it2 = build(card || a, a, cfg);
      if (it2) { if (!it2.t) it2.t = at || clean(txt(card)); items.push(it2); D.built++; }
      else { D.a_fail++; }
    }
  }

  // 3) 薪资锚点（桌面端有薪资的列表）
  if (items.length < 5) {
    var all = document.querySelectorAll('div,li,section,article');
    var nodes = [];
    for (var k2 = 0; k2 < all.length && nodes.length < 300; k2++) {
      var elx = all[k2]; var tx = txt(elx);
      if (!tx || tx.length < 4 || tx.length > 400) continue;
      if (!SAL.test(tx)) continue;
      nodes.push(elx);
    }
    for (var si = 0; si < nodes.length; si++) {
      var cardEl = nodes[si], guard = 0;
      while (cardEl && guard < 5) {
        var ct = txt(cardEl);
        if (ct.length >= 40 && ct.length <= 600) break;
        cardEl = cardEl.parentElement; guard++;
      }
      if (!cardEl) continue;
      var it3 = build(cardEl, cardEl.querySelector('a[href]'), cfg);
      if (it3) items.push(it3);
    }
  }

  // 4) 公众号图文
  if ((location.hostname || '').indexOf('weixin.qq.com') >= 0) {
    var artTitle = oneLine(document.querySelector('#activity-name')) || document.title || '公众号招聘';
    var acc = oneLine(document.querySelector('#js_name')) || '';
    var paras = document.querySelectorAll('#js_content p, #js_content li, #js_content section, #js_content td');
    var hits = [], content = '';
    for (var pi = 0; pi < paras.length; pi++) {
      var pt = txt(paras[pi]); if (!pt || pt.length > 400) continue;
      content += pt + '\n';
      if (/(招聘|岗位|职位|薪资|待遇|简历|投递)/.test(pt) && pt.length >= 8 && hits.length < 20) hits.push(pt);
    }
    if (hits.length) {
      items.push({
        t: artTitle.slice(0, 60), s: (content.match(SAL) || [''])[0].replace(/\s+/g, ''),
        c: acc.slice(0, 30), l: (content.match(CITY) || [''])[0], e: '', ed: '',
        u: location.href, sn: hits.join(' | ').slice(0, 140)
      });
    }
  }

  // 只认"滑块/人机验证"的强信号，避免把登录框当成验证卡住
  var sliderEl = null;
  try {
    sliderEl = document.querySelector(
      ".geetest_panel,.geetest_slider,.geetest_radar,.nc-container,.nc_wrapper,.nc_scale," +
      "[class*=geetest],[id*=geetest],[class*=captcha],[id*=captcha],iframe[src*=captcha]," +
      "[class*=slider-verify],[class*=verify-slider],[class*=drag-verify]"
    );
  } catch (e) {}
  var sliderText = /(拖动滑块|滑动验证|滑动滑块|按住滑块|拖动下方滑块|请按住滑块|人机验证|访问过于频繁|当前访问异常)/;
  if (sliderEl && (sliderEl.offsetParent !== null || sliderEl.getClientRects().length)) res.blocked = true;
  if (!res.blocked && sliderText.test(bodyText.slice(0, 4000))) res.blocked = true;
  if (!items.length && /(登录后查看|请登录|扫码登录)/.test(bodyText.slice(0, 3000))) res.needLogin = true;

  res.diag = D;
  res.items = dedupe(items);
  res.count = res.items.length;
  return JSON.stringify(res);
})();
