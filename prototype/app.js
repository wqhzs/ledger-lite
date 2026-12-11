const app = document.querySelector('#app');
const modal = document.querySelector('#modal');
const discardDialog = document.querySelector('#discard-dialog');
const day = 86400000;
const stamp = (time = Date.now()) => new Date(time + 28800000).toISOString().slice(0, 19);
const id = () => Math.random().toString(36).slice(2);
const esc = value => String(value ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const dateText = s => s.replace('T', ' ');
const money = cents => (cents / 100).toLocaleString('zh-CN', {minimumFractionDigits:2, maximumFractionDigits:2});
const types = {expense:'支出', income:'收入'};
const colors = ['#3284f5','#14b88a','#ff9f31','#a66af4','#ef5a83','#24b9d4'];
const empty = text => `<div class="empty">${text}</div>`;
const btn = (text, action, cls = '', key = '', disabled = false) => `<button type="button" data-action="${action}" data-key="${esc(key)}" class="${cls}" ${disabled ? 'disabled' : ''}>${text}</button>`;
const dateArrow = (symbol,label,action,target,disabled) =>
  btn(symbol,action,'date-arrow',target,disabled).replace('<button',`<button aria-label="${label}" title="${label}"`);
const field = (label, body) => `<label>${label}${body}</label>`;
const input = (name, value = '', attrs = '') => `<input name="${name}" value="${esc(value)}" ${attrs}>`;
const select = (name, options, value) => `<select name="${name}">${options.map(([key,label]) => `<option value="${esc(key)}" ${key === value ? 'selected' : ''}>${esc(label)}</option>`).join('')}</select>`;
const menu = (label, content) => `<details class="menu"><summary aria-label="${label}">${label}</summary><div>${content}</div></details>`;
const demoEntries = [
  ['午餐','工作日午餐',3850,'expense'],
  ['公交地铁','地铁通勤',600,'expense'],
  ['日用品','超市补货',12680,'expense'],
  ['工资','本月工资',1280000,'income'],
  ['晚餐','周末聚餐',18800,'expense'],
  ['服饰','换季衣物',25900,'expense'],
  ['奖金','项目奖金',320000,'income'],
  ['打车','上班打车',3250,'expense']
];
function demoAmount(amount, monthIndex, entryIndex) {
  const variation = (monthIndex * (17 + 2 * entryIndex) + 13 * entryIndex) % 51;
  const percent = entryIndex === 3 ? 97 + variation % 9 : 76 + variation;
  return Math.round(amount * percent / 100);
}
function makeBook(name, sample = false) {
  const book = {id:id(), name, created:stamp(), cats:[], rows:[]};
  const presets = {expense:[['餐饮','早餐','午餐','晚餐'],['交通','公交地铁','打车'],['居家','日用品','房租'],['购物','服饰','数码']],income:[['职业收入','工资','奖金'],['其他收入','利息','礼金']]};
  for (const [type, groups] of Object.entries(presets)) {
    for (const [name,...children] of groups) {
      const parent = id();
      book.cats.push({id:parent, name, type});
      children.forEach(name => book.cats.push({id:id(),name,type,parent}));
    }
  }
  if (sample) {
    const created = book.created;
    const year = Number(created.slice(0,4)), currentMonth = Number(created.slice(5,7));
    for (let m = 1; m <= currentMonth; m++) {
      const monthKey = `${year}-${String(m).padStart(2,'0')}`;
      demoEntries.forEach(([name,note,amount,type],i)=>{
        if ((i === 2 && m % 2 === 0) || (i === 5 && m % 4 === 0) || (i === 6 && m % 3 !== 0)) return;
        const date = Math.min(i * 3 + 1, m === currentMonth ? Number(created.slice(8,10)) : 28);
        const at = `${monthKey}-${String(date).padStart(2,'0')}T08:00:00`;
        const category = book.cats.find(c=>c.name===name && c.type===type);
        book.rows.push({id:id(),category:category.id,type,at:at>created?created:at,created,amount:demoAmount(amount,m,i),note});
      });
    }
    book.variedDemo = true;
  }
  return book;
}
function updateLegacyDemo() {
  // Only update rows that match the original seed batch in the original demo ledger.
  for (const book of data.users.demo_ledger?.books ?? []) {
    if (book.variedDemo) continue;
    const matches = book.rows.flatMap(row=>{
      const index = demoEntries.findIndex(([name,note,amount,type]) =>
        row.note===note && row.amount===amount && row.type===type && book.cats.some(c=>c.id===row.category && c.name===name));
      const created = Date.parse(row.created+'Z'), start = Date.parse(book.created+'Z');
      const m = Number(row.at.slice(5,7));
      const endMonth = Number(book.created.slice(5,7));
      const date = Math.min(index+1, m===endMonth ? Number(book.created.slice(8,10)) : 31);
      const expected = `${row.at.slice(0,7)}-${String(date).padStart(2,'0')}T08:00:00`;
      const originalAt = row.at===expected || (expected>book.created && row.at===row.created);
      const originalYear = row.at.slice(0,4)===book.created.slice(0,4);
      return index>=0 && originalYear && m<=endMonth && created>=start && created-start<=2000 && originalAt ? [{row,index,m}] : [];
    });
    if (matches.length>=4) {
      for (const {row,index,m} of matches) {
        if (!row.deleted) row.amount = demoAmount(row.amount,m,index);
      }
      book.variedDemo = true;
    }
  }
}
function addNovemberDemoRows() {
  const date = '2026-11-08';
  const created = stamp();
  if (created.slice(0,10) < date) return;
  const entries = [
    ['09:12:00','早餐','周日早餐',1850],
    ['12:48:00','午餐','午餐简餐',4200],
    ['17:35:00','日用品','超市采购',8670]
  ];
  for (const book of data.users.demo_ledger?.books ?? []) {
    if (!book.variedDemo || book.novemberDemoAdded) continue;
    for (const [time,name,note,amount] of entries) {
      const category = book.cats.find(c=>c.parent && !c.deleted && c.type==='expense' && c.name===name);
      const at = date+'T'+time;
      if (!category || at>created || book.rows.some(row=>row.at===at && row.note===note)) continue;
      book.rows.push({id:id(),category:category.id,type:category.type,at,created,amount,note});
    }
    if (created>=date+'T17:35:00') book.novemberDemoAdded = true;
  }
}
const storageKey = 'ledger-lite-prototype-v1';
let data;
try { data = JSON.parse(localStorage.getItem(storageKey)); } catch {}
if (!data) {
  const sample = makeBook('日常账本', true);
  data = {users:{demo_ledger:{password:'demo1234',books:[sample,makeBook('旅行账本')]}}, session:null, view:{page:'books',book:''}};
}
updateLegacyDemo();
addNovemberDemoRows();
const save = () => { try { localStorage.setItem(storageKey, JSON.stringify(data)); } catch {} };
const user = () => data.session?.until > Date.now() && Object.hasOwn(data.users,data.session.name) ? data.users[data.session.name] : null;
const book = () => user()?.books.find(b => b.id === data.view.book && !b.deleted);
const cats = () => book().cats.filter(c => !c.deleted);
const cat = key => cats().find(c => c.id === key);
const rows = () => book().rows.filter(r => !r.deleted);
const defaults = () => ({q:'',from:'',to:'',type:'',category:''});
let filters = defaults(), page = 1, chosen = new Set(), catType = 'expense', catQuery = '', collapsed = new Set(), slim = false;
let month = stamp().slice(0,7), year = Number(month.slice(0,4)), pieType = 'expense', register = false;
const titles = {books:'我的账本',trash:'账本回收站',rows:'收支流水',category:'分类管理',stats:'统计分析',account:'账户设置'};
let timer;
function toast(message) {
  const el = document.querySelector('#toast');
  el.textContent = message;
  clearTimeout(timer);
  timer = setTimeout(() => { el.textContent = ''; }, 2800);
}
function go(pageName, bookId = data.view.book) {
  data.view = {page:pageName,book:bookId};
  filters = defaults(); page = 1; chosen.clear(); catQuery = ''; collapsed.clear(); catType = 'expense';
  month = stamp().slice(0,7); year = Number(month.slice(0,4)); pieType = 'expense';
  save(); render();
}
function render() {
  categoryChartObserver?.disconnect();
  categoryChart?.dispose();
  categoryChartObserver = categoryChart = undefined;
  const account = user();
  if (!account) { renderAuth(); return; }
  account.books = account.books.filter(b => !b.deleted || Date.now() - b.deleted < 30 * day);
  if (!book() && ['rows','stats','category'].includes(data.view.page)) data.view = {page:'books'};
  const current = data.view.page;
  const nav = (key, icon, label) => btn(`<span class="icon" aria-hidden="true">${icon}</span><span class="label">${label}</span>`,'go',current === key ? 'active' : '',key).replace('<button','<button aria-label="'+label+'" title="'+label+'"');
  const content = {books:renderBooks,trash:renderBooks,rows:renderRows,category:renderCategories,stats:renderStats,account:renderAccount};
  app.innerHTML = `<div class="layout ${slim ? 'slim' : ''}"><aside><div class="brand"><span class="mark">简</span><span class="label">简账</span></div>
    ${nav('books','▦',book() ? '返回账本列表' : '我的账本')}
    ${book() ? nav('rows','≡','流水')+nav('category','▤','分类')+nav('stats','◫','统计') : nav('trash','♲','回收站')}
    <div class="spacer"></div>${btn('<span class="icon">◧</span><span class="label">收起导航</span>','slim').replace('<button','<button aria-label="切换导航宽度"')}</aside>
    <section><header><h1 class="top-title">${book() && ['rows','category','stats'].includes(current) ? esc(book().name)+' / ' : ''}${titles[current]}</h1>${menu('◉ '+esc(data.session.name),btn('账户设置','go','','account')+btn('退出登录','logout'))}</header>
    <main>${content[current]()}</main></section></div>`;
  if (current==='stats') mountCategoryPie();
}
function renderBooks() {
  const trash = data.view.page === 'trash';
  const books = user().books.filter(b => Boolean(b.deleted) === trash).sort((a,b) => b.created.localeCompare(a.created));
  return (trash ? '<p class="muted">删除的账本保留 30 天，可恢复或彻底删除。</p>' : '')
    + `<div class="grid book-grid">${trash ? '' : btn('＋ 新建账本','book-edit','book new')}${books.map(b => trash
      ? `<article class="book"><h2>${esc(b.name)}</h2><p class="muted">删除于 ${dateText(stamp(b.deleted))}<br>剩余 ${Math.ceil((b.deleted+30*day-Date.now())/day)} 天</p><div class="row">${btn('恢复','restore','',b.id)}${btn('彻底删除','purge','danger',b.id)}</div></article>`
      : `<article class="book">${menu('⋯',btn('编辑','book-edit','',b.id)+btn('删除','book-delete','danger',b.id))}${btn('<strong>'+esc(b.name)+'</strong><br><small>创建于 '+dateText(b.created)+'</small>','open-book','open',b.id)}</article>`).join('') || (trash ? empty('回收站为空') : '')}</div>`;
}
function filtered() {
  return rows().filter(r => (!filters.q || r.note.toLowerCase().includes(filters.q.toLowerCase()))
    && (!filters.from || r.at.slice(0,10) >= filters.from) && (!filters.to || r.at.slice(0,10) <= filters.to)
    && (!filters.type || r.type === filters.type) && (!filters.category || r.category === filters.category || cat(r.category)?.parent === filters.category))
    .sort((a,b) => b.at.localeCompare(a.at) || b.created.localeCompare(a.created));
}
const path = c => c ? (c.parent ? cat(c.parent)?.name+' / ' : '')+c.name : '';
function sumByType(list) {
  const totals = {income:0, expense:0};
  for (const row of list) totals[row.type] += row.amount;
  return [totals.income, totals.expense];
}
function visibleRows() { return filtered().slice((page-1)*20,page*20); }
let dateRangeMonth, dateRangeStart, dateRangeTrigger;
function renderDateRangeCalendar(panel) {
  const first = new Date(dateRangeMonth+'-01T00:00:00Z');
  const weekday = (first.getUTCDay()+6)%7;
  const end = new Date(first);
  end.setUTCMonth(end.getUTCMonth()+1,0);
  const shift = offset => {
    const date = new Date(first);
    date.setUTCMonth(date.getUTCMonth()+offset);
    return date.toISOString().slice(0,7);
  };
  const {from,to} = panel.closest('form').elements;
  const days = Array.from({length:end.getUTCDate()},(_,i)=>{
    const value = dateRangeMonth+'-'+String(i+1).padStart(2,'0');
    const selected = dateRangeStart ? value===dateRangeStart : value===from.value || value===to.value;
    const inRange = !dateRangeStart && from.value && to.value && value>from.value && value<to.value;
    const style = selected?'primary':inRange?'in-range':'';
    return btn(i+1,'range-day',style,value).replace('<button',`<button aria-label="${value}" aria-pressed="${selected}"`);
  }).join('');
  panel.innerHTML = `<div class="range-calendar-heading">
    ${dateArrow('‹','上个月','range-month',shift(-1),dateRangeMonth==='0001-01')}
    <strong>${first.getUTCFullYear()}年${first.getUTCMonth()+1}月</strong>
    ${dateArrow('›','下个月','range-month',shift(1),dateRangeMonth==='9999-12')}
    </div>
    <p aria-live="polite">${dateRangeStart?'已选 '+dateRangeStart+'，请选择结束日期':'请选择开始日期'}</p>
    <div class="calendar-days">${'一二三四五六日'.split('').map(day=>`<span>${day}</span>`).join('')}
    ${'<span aria-hidden="true"></span>'.repeat(weekday)}${days}</div>`;
}
function closeDateRange(focus = false) {
  const panel = document.querySelector('#date-range-calendar:not([hidden])');
  if (!panel) return;
  panel.hidden = true;
  dateRangeTrigger?.setAttribute('aria-expanded','false');
  if (focus) dateRangeTrigger?.focus();
}
const filterOption = (label,action,key,active) =>
  btn(esc(label),action,active?'active':'',key).replace('<button',`<button aria-pressed="${active}"`);
function renderTypeFilterOptions(selected) {
  return Object.entries(types).map(([key,label])=>
    filterOption(label,'filter-type-select',key,key===selected)).join('');
}
function renderTypePicker(selected) {
  return `${input('type',selected,'type="hidden"')}
    <details class="filter-picker">
      <summary${selected?'':' class="placeholder"'}>${types[selected]||'请选择'}</summary>
      <div class="filter-options type-filter-options">${renderTypeFilterOptions(selected)}</div>
    </details>`;
}
function renderCategoryOptions(type, selected, activeParent, allowParent) {
  const categories = cats().filter(c=>!type || c.type===type);
  const parents = categories.filter(c=>!c.parent);
  const selection = categories.find(c=>c.id===selected);
  const parent = parents.find(c=>c.id===(activeParent||selection?.parent||selection?.id)) || parents[0];
  const children = parent ? categories.filter(c=>c.parent===parent.id) : [];
  const parentOption = parent && allowParent ? filterOption('全部'+parent.name,'filter-category-select',parent.id,selected===parent.id) : '';
  return `<div class="category-filter-columns">
    <div role="group" aria-label="一级分类">
      ${parents.map(c=>filterOption(c.name,'filter-category-parent',c.id,c===parent)).join('')}
    </div>
    <div role="group" aria-label="二级分类">
      ${parentOption+children.map(c=>filterOption(c.name,'filter-category-select',c.id,selected===c.id)).join('') || empty('暂无二级分类')}
    </div>
  </div>`;
}
function renderCategoryPicker(type, selected = '', allowParent = false) {
  return `${input('category',selected,'type="hidden"')}
    <details class="filter-picker category-filter-picker" data-category-type="${esc(type)}" data-allow-parent="${allowParent}">
      <summary${selected?'':' class="placeholder"'}>${esc(path(cat(selected))||'请选择')}</summary>
      <div class="filter-options category-filter-options">${renderCategoryOptions(type,selected,'',allowParent)}</div>
    </details>`;
}
function updateCategoryPicker(picker, type, selected) {
  picker.dataset.categoryType=type;
  const summary=picker.querySelector('summary');
  summary.textContent=path(cat(selected))||'请选择';
  summary.classList.toggle('placeholder',!selected);
  picker.querySelector('.category-filter-options').innerHTML=renderCategoryOptions(type,selected,'',picker.dataset.allowParent==='true');
}
function renderRows() {
  const all = filtered(), list = all.slice((page-1)*20,page*20), pages = Math.max(1,Math.ceil(all.length/20));
  const [income, expense] = sumByType(all);
  let lastDate;
  return `<div class="page-actions flow-toolbar">
      <section class="flow-summary" aria-label="筛选结果汇总">
        <dl>
          <div><dt>结余</dt><dd class="money">${money(income-expense)}</dd></div>
          <div><dt>收入</dt><dd class="money income">${money(income)}</dd></div>
          <div><dt>支出</dt><dd class="money expense">${money(expense)}</dd></div>
        </dl>
      </section>
      <div class="actions">${btn('导出 Excel','export','','',!all.length)}${btn('＋ 记一笔','row-edit','primary')}</div>
    </div>
    <form id="filters" class="panel filters">${field('备注搜索',input('q',filters.q,'placeholder="输入备注关键词"'))}
      <div class="date-range" role="group" aria-labelledby="date-range-label">
        <span id="date-range-label">日期筛选</span>
        ${input('from',filters.from,'type="hidden"')}${input('to',filters.to,'type="hidden"')}
        ${[['from','开始日期'],['to','结束日期']].map(([name,label])=>btn(filters[name]||label,'range-open',filters[name]?'range-trigger':'range-trigger placeholder',name)
          .replace('<button',`<button aria-label="${label}${filters[name]?' '+filters[name]:''}" aria-controls="date-range-calendar" aria-expanded="false"`)).join('')}
        <div id="date-range-calendar" class="date-range-calendar" role="group" aria-label="选择日期范围" hidden></div>
      </div>
      <div class="filter-field" role="group" aria-labelledby="type-filter-label">
        <span class="filter-label" id="type-filter-label">收支类型</span>
        ${renderTypePicker(filters.type)}
      </div>
      <div class="filter-field" role="group" aria-labelledby="category-filter-label">
        <span class="filter-label" id="category-filter-label">分类</span>
        ${renderCategoryPicker(filters.type,filters.category,true)}
      </div>
      <button class="primary">查询</button>${btn('重置','clear')}</form>
    <section class="panel"><div class="heading"><span>${all.length} 条流水 ${chosen.size ? ' · 已选 '+chosen.size+' 条' : ''}</span><div class="row">
    ${btn('选中全部筛选结果','select-all','','',!all.length)}${chosen.size ? btn('取消选择','unselect') : ''}${btn('批量删除','bulk','danger','',!chosen.size)}</div></div>
    ${list.length ? `<div class="table"><table><thead><tr><th><input type="checkbox" aria-label="选择当前页" data-check="page" ${list.every(r=>chosen.has(r.id))?'checked':''}></th><th>发生时间</th><th>类型</th><th>分类</th><th>备注</th><th>金额（CNY）</th><th>操作</th></tr></thead><tbody>${list.map(r => {
      const d = r.at.slice(0,10), group = d === lastDate ? '' : `<tr class="date"><td colspan="7">${d}</td></tr>`;
      lastDate = d;
      const categoryName = esc(cat(r.category)?.name);
      return group+`<tr><td><input type="checkbox" aria-label="选择流水" data-check="${r.id}" ${chosen.has(r.id)?'checked':''}></td><td>${dateText(r.at)}</td><td>${types[r.type]}</td><td title="${categoryName}">${categoryName}</td><td class="note" title="${esc(r.note)}">${esc(r.note)||'—'}</td><td class="money ${r.type}">${r.type==='income'?'+':'−'}${money(r.amount)}</td><td>${btn('编辑','row-edit','link',r.id)}${btn('删除','row-delete','link danger',r.id)}</td></tr>`;
    }).join('')}</tbody></table></div>` : empty(all.length ? '当前页没有流水，请返回上一页。' : '没有符合条件的流水。当前无可导出的流水。')}
    <div class="row footer"><small>第 ${page} / ${pages} 页 · 每页 20 条</small><div class="row">${btn('上一页','page','',page-1,page<=1)}${btn('下一页','page','',page+1,page>=pages)}</div></div></section>`;
}
function renderCategories() {
  const current = cats().filter(c => c.type === catType);
  const query = catQuery.toLowerCase();
  const matches = c => c.name.toLowerCase().includes(query);
  const controls = c => `<span class="category-controls">${btn('编辑','cat-edit','link',c.id)}${btn('删除','cat-delete','link danger',c.id)}</span>`;
  const parents = current.filter(c => !c.parent).reverse().filter(c => matches(c) || current.some(child=>child.parent===c.id && matches(child)));
  const categoriesById = new Map(current.map(c=>[c.id,c]));
  const totals = new Map();
  for (const row of rows()) {
    const child = categoriesById.get(row.category);
    if (row.type!==catType || !child?.parent) continue;
    totals.set(child.id,(totals.get(child.id)||0)+row.amount);
    totals.set(child.parent,(totals.get(child.parent)||0)+row.amount);
  }
  const amounts = new Map(current.map(c=>[c.id,money(totals.get(c.id)||0)]));
  let amountWidth = 6;
  for (const value of amounts.values()) amountWidth = Math.max(amountWidth,value.length);
  const amountCell = key => `<td class="category-amount money"><span>${amounts.get(key)}</span></td>`;
  const table = `<div class="table category-table"><table style="--category-amount-width:calc(${amountWidth} * .62rem)">
    <thead><tr><th scope="col">分类名称</th><th class="category-amount" scope="col"><span>${types[catType]}</span></th><th scope="col"><span class="category-controls">操作</span></th></tr></thead>
    <tbody>${parents.map(parent=>{
      const expanded = Boolean(query) || !collapsed.has(parent.id);
      const toggle = btn(`<span aria-hidden="true">${expanded?'▾':'▸'}</span> ${esc(parent.name)}`,'fold','link',parent.id)
        .replace('<button',`<button aria-expanded="${expanded}"`);
      const children = expanded
        ? current.filter(c=>c.parent===parent.id && (matches(parent)||matches(c))).reverse()
        : [];
      return `<tr class="category-parent"><th scope="row">${toggle}</th>${amountCell(parent.id)}<td>${controls(parent)}</td></tr>
        ${children.map(c=>`<tr><td class="category-child">${esc(query?path(c):c.name)}</td>${amountCell(c.id)}<td>${controls(c)}</td></tr>`).join('')}`;
    }).join('') || '<tr><td colspan="3" class="empty">未找到分类</td></tr>'}</tbody>
    </table></div>`;
  return `<div class="page-actions category-toolbar">
    <div class="tabs">${Object.entries(types).map(([key,label])=>btn(label+'分类','cat-type',key===catType?'active':'',key)).join('')}</div>
    <div class="actions">${btn('新建一级分类','cat-new','','parent')}${btn('新建二级分类','cat-new','primary','child',!current.some(c=>!c.parent))}</div>
    </div>
    <section class="panel"><form class="filters" id="cat-search">${field('搜索当前分类',input('q',catQuery,'placeholder="输入分类名称"'))}<button>搜索</button>${btn('清空','cat-clear')}</form>
    ${table}</section>`;
}
let categoryChart, categoryChartObserver;
function categoryPieOptions(slices, width) {
  const compact = width < 360;
  return {
    animation: false,
    series: [{
      type: 'pie',
      center: ['50%', '50%'],
      radius: Math.min(76, Math.floor(width * (compact ? 0.15 : 0.17))),
      avoidLabelOverlap: true,
      label: {
        show: true, position: 'outside', alignTo: 'none', bleedMargin: 4, distanceToLabelLine: 5,
        color: '#676b70', fontSize: 13, lineHeight: 17, overflow: 'truncate',
        formatter: ({data}) => data.name + ' ' + data.percent
      },
      labelLine: {show: true, length: compact ? 10 : 15, length2: compact ? 8 : 12, smooth: false},
      emphasis: {scale: false},
      data: slices.map(({name,amount,percent,color})=>({
        name, value: amount, percent, itemStyle: {color}, labelLine: {lineStyle: {color, width: 1.5}}
      }))
    }]
  };
}
function mountCategoryPie() {
  const container = app.querySelector('[data-category-pie]');
  if (!container) return;
  if (!window.echarts) {
    container.textContent = '饼图加载失败，请查看下方分类明细。';
    return;
  }
  const slices = JSON.parse(container.dataset.categoryPie);
  const chart = window.echarts.init(container, null, {renderer:'svg'});
  categoryChart = chart;
  const update = () => {
    const width = container.clientWidth;
    if (!width || chart.isDisposed()) return;
    chart.resize();
    chart.setOption(categoryPieOptions(slices,width));
  };
  update();
  categoryChartObserver = new ResizeObserver(update);
  categoryChartObserver.observe(container);
}
function renderYearOptions(decade) {
  const currentYear = Number(stamp().slice(0,4));
  const firstYear = Math.max(1,decade);
  const years = Array.from({length:decade+10-firstYear},(_,i)=>firstYear+i);
  return `<div class="year-page">
    ${dateArrow('‹','前十年','year-decade',decade-10,decade===0)}
    <span aria-live="polite">${firstYear}–${decade+9}年</span>
    ${dateArrow('›','后十年','year-decade',decade+10,decade+10>currentYear)}
  </div><div class="year-grid">${years.map(value=>{
    const label = value===currentYear?'本年':value;
    const classes = ['year-option',value===year?'selected':'',value===currentYear?'current':''].join(' ');
    return btn(label,'select-year',classes,value,value>currentYear)
      .replace('<button',`<button aria-label="${value}年"${value===year?' aria-current="true"':''}`);
  }).join('')}</div>`;
}
function renderStats() {
  const monthly = rows().filter(r=>r.at.startsWith(month));
  const adjacentMonth = offset => {
    const date = new Date(month+'-01T00:00:00Z');
    date.setUTCMonth(date.getUTCMonth()+offset);
    return date.toISOString().slice(0,7);
  };
  const previousMonth = adjacentMonth(-1), nextMonth = adjacentMonth(1);
  const totals = list => {
    const [income,expense] = sumByType(list);
    const items = [['结余',income-expense,'balance'],['收入',income,'income'],['支出',expense,'expense']];
    return `<dl class="stats-summary">${items.map(([label,amount,style])=>
      `<div class="${style}"><dt>${label}</dt><dd class="money">${money(amount)}</dd></div>`
    ).join('')}</dl>`;
  };
  const groups = new Map();
  monthly.filter(r=>r.type===pieType).forEach(r=>{
    const child = cat(r.category);
    if (!child?.parent) return;
    groups.set(child.id,(groups.get(child.id)||0)+r.amount);
  });
  const entries = [...groups].sort((a,b)=>b[1]-a[1]);
  const total = entries.reduce((sum,[,amount])=>sum+amount,0);
  const slices = entries.map(([key,amount],i)=>({
    amount,name:cat(key)?.name||'',
    percent:(amount/total*100).toFixed(1)+'%',color:colors[i%colors.length]
  }));
  const currentYear = Number(stamp().slice(0,4));
  const months = Array.from({length:12},(_,i)=>`${String(year).padStart(4,'0')}-${String(i+1).padStart(2,'0')}`);
  const series = months.map(m=>sumByType(rows().filter(r=>r.at.startsWith(m))));
  const max = Math.max(1,...series.flat()), x = i=>22+i*42, y = value=>144-value/max*115;
  const tips = series.map(([inc,exp],i)=>`${months[i]} · 收入 ${money(inc)} · 支出 ${money(exp)}`);
  return `<div class="stats-layout"><div class="stats-column">
      <section class="panel stats-overview"><div class="heading"><h2>月度收支概览</h2>
      <div class="date-navigation">
      ${dateArrow('‹','上个月','select-month',previousMonth,month==='0001-01')}
      <div class="month-picker"><span aria-hidden="true">${esc(month.slice(0,4))}年${Number(month.slice(5))}月</span>
      ${input('month',month,'type="month" aria-label="选择月份" data-stat="month" max="'+stamp().slice(0,7)+'"')}</div>
      ${dateArrow('›','下个月','select-month',nextMonth,nextMonth>stamp().slice(0,7))}
      </div>
      </div>${totals(monthly)}</section>
      <section class="panel"><h2>分类占比</h2><div class="tabs">${Object.entries(types).map(([key,label])=>btn(label,'pie-type',key===pieType?'active':'',key)).join('')}</div>
      ${slices.length ? `<div class="category-pie" role="img" aria-label="分类占比饼图" data-category-pie="${esc(JSON.stringify(slices))}" style="height:${Math.max(230, slices.length*20+70)}px"></div><ol class="category-ranking" aria-label="分类占比排名">${slices.map(({amount,name,percent,color})=>{
        const label = `<span><span aria-hidden="true" style="color:${color}">●</span> ${esc(name)}</span><span>${money(amount)} · ${percent}</span>`;
        return `<li><div class="row">${label}</div></li>`;
      }).join('')}</ol>` : empty('本月暂无此类型的流水')}</section></div>
      <div class="stats-column"><section class="panel stats-overview"><div class="heading"><h2>账本累计概览</h2></div>${totals(rows())}</section>
      <section class="panel trend"><div class="heading"><h2>年度收支趋势</h2>
      <div class="date-navigation">
        ${dateArrow('‹','上一年','select-year',year-1,year<=1)}
        <details class="year-picker"><summary aria-label="选择年份，当前 ${year} 年">${year}年</summary>
          <div class="year-options">${renderYearOptions(Math.floor(year/10)*10)}</div>
        </details>
        ${dateArrow('›','下一年','select-year',year+1,year>=currentYear)}
      </div></div>
      <p><span class="trend-income">● 收入</span>　<span class="trend-expense">● 支出</span></p>
      <svg viewBox="0 0 510 174" role="img" aria-label="年度收入和支出折线图">
      ${[29,67,105,144].map(v=>`<path d="M22 ${v}H484" stroke="#dce5ef"/>`).join('')}
      ${['income','expense'].map((type,s)=>`<g class="trend-${type}"><polyline fill="none" stroke="currentColor" stroke-width="3" points="${series.map((v,i)=>x(i)+','+y(v[s])).join(' ')}"/>${series.map((v,i)=>`<circle cx="${x(i)}" cy="${y(v[s])}" r="5" fill="currentColor"><title>${tips[i]}</title></circle>`).join('')}</g>`).join('')}
      <g class="trend-axis" text-anchor="middle">${months.map((_,i)=>`<text x="${x(i)}" y="166">${i+1}月</text>`).join('')}</g>
      </svg></section></div></div>`;
}
const password = (name, label) => `<div class="password-field">
  <label for="password-${name}">${label}</label>
  <div class="password-input">
    <input id="password-${name}" name="${name}" type="password" required maxlength="20">
    <button type="button" class="password-toggle" data-action="password" data-key="${name}" aria-label="显示${label}" aria-controls="password-${name}" aria-pressed="false">
      <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
        <path d="M2 12s3.6-6 10-6 10 6 10 6-3.6 6-10 6S2 12 2 12Z"/><circle cx="12" cy="12" r="2.5"/>
        <path class="password-slash" d="m4 4 16 16"/>
      </svg>
    </button>
  </div>
</div>`;
function renderAuth() {
  app.innerHTML = `<main class="auth"><section class="panel"><div class="brand"><span class="mark">简</span>简账</div><h1>${register?'创建账号':'登录简账'}</h1>
    <p class="muted">${register?'账号使用 4–20 位字母、数字或下划线。密码使用 8–20 位字符并包含字母和数字。':'使用演示账号 demo_ledger，密码 demo1234。'}</p>
    <form id="auth">${field('账号名称',input('name','','required maxlength="20" autocomplete="username"'))}<p class="error" data-name-error></p>
    ${password('password','密码')}${register?password('repeat','确认密码'):''}<p class="error" role="alert"></p><button class="primary">${register?'注册并登录':'登录'}</button>
    ${btn(register?'已有账号，返回登录':'创建账号','auth-mode','link')}</form></section></main>`;
}
function renderAccount() {
  return `<section class="panel"><h2>账户信息</h2><p>账号名称　<strong>${esc(data.session.name)}</strong></p></section>
    <section class="panel"><h2>安全设置</h2>${btn('修改密码','change-password')}</section>
    <section class="panel risk"><h2>危险操作</h2><p class="muted">注销后账号立即停用，注销不可撤销。账号与数据保留 30 天。</p>${btn('注销账号','close-account','danger')}</section>`;
}
let onSubmit, initialFields;
const values = form => Object.fromEntries(new FormData(form));
const signature = form => JSON.stringify(values(form));
function show(title, body, submit, options = {}) {
  modal.innerHTML = `<form><h2>${title}</h2>${body}<p class="error" role="alert"></p><div class="actions">${btn(options.readOnly?'关闭':'取消','cancel-modal')}${submit ? `<button class="primary ${options.danger?'danger':''}">${options.label||'保存'}</button>` : ''}</div></form>`;
  onSubmit = submit;
  initialFields = options.dirty ? signature(modal.querySelector('form')) : null;
  if (!modal.open) modal.showModal();
  else modal.querySelector('input,select,button')?.focus();
}
function closeModal() {
  if (initialFields && signature(modal.querySelector('form')) !== initialFields) {
    if (!discardDialog.open) discardDialog.showModal();
    return;
  }
  modal.close();
}
modal.addEventListener('cancel',event=>{event.preventDefault(); closeModal();});
function commit(message) {
  if (modal.open) modal.close();
  save(); render(); toast(message);
}
function confirmAction(title,message,apply,danger=false) {
  show(title,`<p>${message}</p>`,apply,{label:'确认',danger});
}
const nameValid = s => /^[\p{Script=Han}a-zA-Z0-9]{1,12}$/u.test(s);
const passwordValid = s => s.length>=8 && s.length<=20 && /[a-z]/i.test(s) && /\d/.test(s);
function editBook(target) {
  show(target?'编辑账本':'新建账本',field('账本名称',input('name',target?.name,'required maxlength="12"'))+'<small>使用 1–12 个中文、英文字母或数字。</small>',({name})=>{
    if (!nameValid(name)) return '请输入符合格式的账本名称。';
    if (user().books.some(b=>b!==target && b.name===name)) return '此名称已被使用，请更换名称。';
    if (target) target.name = name;
    else user().books.unshift(makeBook(name));
    commit(target?'账本已更新':'账本已创建');
  },{dirty:true});
}
function editCategory(target, child) {
  const parents = cats().filter(c=>!c.parent && c.type===catType);
  show(target?'编辑分类':child?'新建二级分类':'新建一级分类',
    field('分类名称',input('name',target?.name,'required maxlength="12"'))+
    (child ? field('所属一级分类',select('parent',parents.map(c=>[c.id,c.name]),target?.parent)) : ''),
    ({name,parent})=>{
      if (!nameValid(name)) return '使用 1–12 个中文、英文字母或数字。';
      if (child && !parents.some(c=>c.id===parent)) return '请选择当前收支类型下可用的一级分类。';
      if (cats().some(c=>c!==target && c.name.toLowerCase()===name.toLowerCase())) return '当前账本已存在同名分类。';
      if (target) {
        target.name = name;
        if (child) target.parent = parent;
      } else {
        book().cats.push({id:id(),name,type:catType,parent:child?parent:undefined});
      }
      commit('分类已保存');
    },{dirty:true});
}
function editRow(row) {
  show(row?'编辑流水':'记一笔',
    (row ? field('收支类型',input('fixedType',types[row.type],'readonly'))
      : `<div class="filter-field" role="group" aria-labelledby="row-type-label"><span class="filter-label" id="row-type-label">收支类型</span>${renderTypePicker('expense')}</div>`)
    + field('金额（元）',input('amount',row?(row.amount/100).toFixed(2):'','required inputmode="decimal" data-amount-input placeholder="0.00"'))
    + `<div class="filter-field" role="group" aria-labelledby="row-category-label">
      <span class="filter-label" id="row-category-label">分类</span>${renderCategoryPicker(row?.type||'expense',row?.category)}
      </div>`
    + field('发生时间（北京时间）',input('at',row?.at||stamp(),'type="datetime-local" step="1" required max="'+stamp()+'"'))
    + field('备注（最多 100 字）',`<textarea name="note">${esc(row?.note)}</textarea>`),
    form=>{
      if (!/^\d+(\.\d{1,2})?$/.test(form.amount)) return '金额须大于 0，且最多保留两位小数。';
      const [whole,decimal=''] = form.amount.split('.');
      const amount = Number(whole)*100+Number(decimal.padEnd(2,'0'));
      if (!Number.isSafeInteger(amount) || amount<=0) return '请输入有效的正金额。';
      const type = row?.type||form.type;
      if (!cat(form.category)?.parent || cat(form.category).type!==type) return '请选择对应收支类型的二级分类。';
      const at = form.at.length === 16 ? form.at+':00' : form.at;
      if (at>stamp()) return '发生时间不能晚于当前时间。';
      const note = form.note.trim();
      const count = typeof Intl.Segmenter === 'function' ? [...new Intl.Segmenter('zh',{granularity:'grapheme'}).segment(note)].length : [...note].length;
      if (count>100) return '备注最多 100 字。';
      const changes = {type,category:form.category,amount,at,note};
      if (row) Object.assign(row,changes);
      else book().rows.push({...changes,id:id(),created:stamp()});
      commit('流水已保存');
    },{dirty:true});
}
function removeRows(ids, bulk) {
  confirmAction(bulk?'批量删除':'删除流水',bulk?`确定删除选中的 ${ids.size} 条流水吗？`:'确定要删除该流水吗？',()=>{
    rows().filter(r=>ids.has(r.id)).forEach(r=>{r.deleted=Date.now();});
    chosen.clear();
    page = Math.min(page, Math.max(1, Math.ceil(filtered().length / 20)));
    commit('流水已删除');
  },true);
}
function removeCategory(target) {
  const ids = new Set([target.id,...cats().filter(c=>c.parent===target.id).map(c=>c.id)]);
  confirmAction('删除分类','你确定要删除该分类吗？',()=>{
    if (rows().some(r=>ids.has(r.category))) {
      show('无法删除分类','<p>该分类或其子分类仍被正常流水使用，请先修改相关流水的分类。</p>',null,{readOnly:true});
      return;
    }
    cats().filter(c=>ids.has(c.id)).forEach(c=>{c.deleted=Date.now();});
    commit('分类已删除');
  },true);
}
function accountDialog(close) {
  show(close?'注销账号':'修改密码',
    (close?'<p>注销后账号立即停用，且不可撤销。30 天后删除账号与全部账本数据。</p>':'')+
    password('current','当前密码')+(close?'':password('next','新密码')+password('repeat','确认新密码')),
    ({current,next,repeat})=>{
      if (current!==user().password) return '当前密码错误。';
      if (close) {
        user().deleted=Date.now(); data.session=null; register=false; slim=false;
        commit('账号已注销'); return;
      }
      if (!passwordValid(next)) return '新密码须为 8–20 位字符，并包含字母和数字。';
      if (next!==repeat) return '两次输入的密码不一致。';
      user().password=next; commit('密码已修改');
    },{label:close?'确认注销':'保存新密码',danger:close});
}
function authSubmit(form) {
  const v = values(form), key = v.name.toLowerCase();
  const nameError = form.querySelector('[data-name-error]');
  nameError.textContent = '';
  if (Object.hasOwn(data.users,key) && data.users[key].deleted && Date.now()-data.users[key].deleted>=30*day) delete data.users[key];
  let account = Object.hasOwn(data.users,key) ? data.users[key] : null;
  if (register) {
    if (!/^[a-z\d_]{4,20}$/i.test(v.name)) { nameError.textContent='请输入 4–20 位字母、数字或下划线。'; return; }
    if (account) { nameError.textContent='该账号已被注册，请更换账号。'; return; }
    if (!passwordValid(v.password)) return '密码须为 8–20 位字符，并包含字母和数字。';
    if (v.password!==v.repeat) return '两次输入的密码不一致。';
    account = {password:v.password,books:[]};
    Object.defineProperty(data.users,key,{value:account,enumerable:true,configurable:true});
  } else {
    if (!account) return '账号不存在。';
    if (account.deleted) return '该账号已注销。';
    if (account.locked > Date.now()) return '该账号已被锁定，请在 '+Math.ceil((account.locked-Date.now())/60000)+' 分钟后重试。';
    if (account.locked) { account.locked=0; account.failures=0; }
    if (account.password!==v.password) {
      account.failures=(account.failures||0)+1;
      if (account.failures>=5) account.locked=Date.now()+900000;
      save();
      return account.locked?'该账号已被锁定，请在 15 分钟后重试。':'密码错误。';
    }
  }
  account.failures=0;
  data.session={name:key,until:Date.now()+30*day};
  register=false; slim=false; go('books','');
}
function applyFilters(form) {
  const next = values(form);
  if (next.from && next.to && next.from>next.to) { toast('结束日期不能早于开始日期'); return; }
  filters=next; page=1; chosen.clear(); render();
}
document.addEventListener('submit',event=>{
  event.preventDefault();
  const form=event.target;
  let error;
  if (form.id==='auth') error=authSubmit(form);
  else if (form.id==='filters') applyFilters(form);
  else if (form.id==='cat-search') {catQuery=values(form).q.trim(); render();}
  else if (modal.contains(form)) error=onSubmit?.(values(form));
  if (form.querySelector('[role=alert]')) form.querySelector('[role=alert]').textContent=error||'';
});
document.addEventListener('input',event=>{
  const input=event.target;
  if (!input.matches('[data-amount-input]')) return;
  if (/^\d*(?:\.\d*)?$/.test(input.value)) input.dataset.lastAmount=input.value;
  else input.value=input.dataset.lastAmount??input.defaultValue;
});
document.addEventListener('change',event=>{
  const el=event.target;
  if (el.dataset.check) {
    const keys=el.dataset.check==='page'?visibleRows().map(r=>r.id):[el.dataset.check];
    keys.forEach(key=>el.checked?chosen.add(key):chosen.delete(key));
    render();
  }
  if (el.dataset.stat==='month') {
    if (el.value && el.validity.valid) month=el.value;
    render();
  }
});
document.addEventListener('keydown',event=>{
  if (event.key==='Escape' && event.target.closest('.date-range')) closeDateRange(true);
  const filterPicker=event.target.closest('.filter-picker[open]');
  if (event.key==='Escape' && filterPicker) {
    filterPicker.open=false;
    filterPicker.querySelector('summary').focus();
  }
  const picker = event.target.closest('.year-picker[open]');
  if (event.key==='Escape' && picker) {
    picker.open=false;
    picker.querySelector('summary').focus();
  }
});
document.addEventListener('click',event=>{
  if (!event.target.closest('.date-range')) closeDateRange();
  const openFilterPicker=document.querySelector('.filter-picker[open]');
  if (openFilterPicker && !openFilterPicker.contains(event.target)) openFilterPicker.open=false;
  if (!event.target.closest('.year-picker')) document.querySelector('.year-picker[open]')?.removeAttribute('open');
  const monthInput=event.target.closest('input[data-stat="month"]');
  if (monthInput) {
    monthInput.showPicker?.();
    return;
  }
  const control=event.target.closest('[data-action]');
  if (!control) return;
  const {action,key}=control.dataset;
  control.closest('details.menu')?.removeAttribute('open');
  const targetBook=()=>user().books.find(b=>b.id===key);
  const targetRow=()=>rows().find(r=>r.id===key);
  switch(action) {
    case 'go': go(key,['books','trash'].includes(key)?'':data.view.book); break;
    case 'slim': slim=!slim; render(); break;
    case 'open-book': go('rows',key); break;
    case 'book-edit': editBook(key?targetBook():null); break;
    case 'book-delete':
      confirmAction('删除账本','你确定要删除该账本吗？',()=>{
        targetBook().deleted=Date.now(); commit('账本已移至回收站');
      },true); break;
    case 'restore':
      confirmAction('恢复账本','确定恢复该账本吗？',()=>{delete targetBook().deleted; commit('账本已恢复');}); break;
    case 'purge':
      confirmAction('彻底删除账本','确定彻底删除该账本及全部数据吗？此操作不可恢复。',()=>{
        user().books=user().books.filter(b=>b.id!==key); commit('账本已彻底删除');
      },true); break;
    case 'page': page=Number(key); render(); break;
    case 'clear': filters=defaults(); chosen.clear(); page=1; render(); break;
    case 'filter-type-select': {
      const form=control.form;
      const {type,category}=form.elements;
      const picker=control.closest('.filter-picker');
      type.value=key;
      const summary=picker.querySelector('summary');
      summary.textContent=types[key]||'请选择';
      summary.classList.toggle('placeholder',!key);
      picker.querySelector('.type-filter-options').innerHTML=renderTypeFilterOptions(key);
      picker.open=false;
      summary.focus();
      if (key && cat(category.value)?.type!==key) category.value='';
      updateCategoryPicker(form.querySelector('.category-filter-picker'),key,category.value);
      break;
    }
    case 'filter-category-parent': {
      const panel=control.closest('.category-filter-options');
      const picker=control.closest('.category-filter-picker');
      const {category}=control.form.elements;
      const scroll = control.parentElement.scrollTop;
      panel.innerHTML=renderCategoryOptions(picker.dataset.categoryType,category.value,key,picker.dataset.allowParent==='true');
      const parent=panel.querySelector(`[data-key="${key}"][data-action="filter-category-parent"]`);
      parent.parentElement.scrollTop=scroll;
      parent.focus({preventScroll:true});
      break;
    }
    case 'filter-category-select': {
      const picker=control.closest('.category-filter-picker');
      const {category}=control.form.elements;
      category.value=key;
      updateCategoryPicker(picker,picker.dataset.categoryType,key);
      picker.open=false;
      picker.querySelector('summary').focus();
      break;
    }
    case 'range-open': {
      const panel=control.closest('.date-range').querySelector('#date-range-calendar');
      const sameTrigger = dateRangeTrigger===control && !panel.hidden;
      closeDateRange();
      if (sameTrigger) break;
      dateRangeTrigger=control;
      const {from,to}=control.form.elements;
      dateRangeMonth=(control.form.elements[key].value||from.value||to.value||stamp()).slice(0,7);
      dateRangeStart='';
      panel.hidden=false;
      control.setAttribute('aria-expanded','true');
      renderDateRangeCalendar(panel);
      break;
    }
    case 'range-month': {
      dateRangeMonth=key;
      const panel=control.closest('.date-range-calendar');
      const label=control.getAttribute('aria-label');
      renderDateRangeCalendar(panel);
      (panel.querySelector(`button[aria-label="${label}"]:enabled`)||panel.querySelector('button:enabled'))?.focus();
      break;
    }
    case 'range-day': {
      const panel=control.closest('.date-range-calendar');
      if (!dateRangeStart) {
        dateRangeStart=key;
        renderDateRangeCalendar(panel);
        panel.querySelector(`[data-key="${key}"]`)?.focus();
        break;
      }
      const form=control.form;
      const [from,to]=[dateRangeStart,key].sort();
      for (const [name,value,label] of [['from',from,'开始日期'],['to',to,'结束日期']]) {
        form.elements[name].value=value;
        const trigger=form.querySelector(`.range-trigger[data-key="${name}"]`);
        trigger.textContent=value;
        trigger.classList.remove('placeholder');
        trigger.setAttribute('aria-label',label+' '+value);
      }
      closeDateRange(true);
      break;
    }
    case 'select-all': chosen=new Set(filtered().map(r=>r.id)); render(); break;
    case 'unselect': chosen.clear(); render(); break;
    case 'row-edit': editRow(key?targetRow():null); break;
    case 'row-delete': removeRows(new Set([key]),false); break;
    case 'bulk': removeRows(chosen,true); break;
    case 'cat-type': catType=key; catQuery=''; render(); break;
    case 'cat-clear': catQuery=''; render(); break;
    case 'fold': collapsed.has(key)?collapsed.delete(key):collapsed.add(key); render(); break;
    case 'cat-new': editCategory(null,key==='child'); break;
    case 'cat-edit': editCategory(cat(key),Boolean(cat(key).parent)); break;
    case 'cat-delete': removeCategory(cat(key)); break;
    case 'pie-type': pieType=key; render(); break;
    case 'select-month': if (key>='0001-01' && key<=stamp().slice(0,7)) {month=key; render();} break;
    case 'year-decade': {
      const decade = Number(key);
      const panel = control.closest('.year-options');
      if (panel && decade>=0 && decade<=Number(stamp().slice(0,4))) {
        const label = control.getAttribute('aria-label');
        panel.innerHTML=renderYearOptions(decade);
        if (event.detail===0) (panel.querySelector(`button[aria-label="${label}"]:enabled`) || panel.querySelector('button:enabled'))?.focus();
      }
      break;
    }
    case 'select-year': {
      const target = Number(key);
      if (target>=1 && target<=Number(stamp().slice(0,4))) {
        year=target;
        render();
      }
      break;
    }
    case 'export': exportRows(); break;
    case 'auth-mode': register=!register; renderAuth(); break;
    case 'password': {
      const field=control.form.elements[key], visible=field.type==='password';
      field.type=visible?'text':'password';
      control.setAttribute('aria-pressed',String(visible));
      break;
    }
    case 'cancel-modal': closeModal(); break;
    case 'keep-editing': discardDialog.close(); break;
    case 'discard-edits': discardDialog.close(); modal.close(); break;
    case 'change-password': accountDialog(false); break;
    case 'close-account': accountDialog(true); break;
    case 'logout': confirmAction('退出登录','确定退出当前会话吗？',()=>{
      data.session=null; register=false; slim=false; commit('已退出登录');
    }); break;
  }
});
window.addEventListener('storage',event=>{
  if (event.key!==storageKey || !event.newValue) return;
  const next=JSON.parse(event.newValue);
  if (next.session?.name!==data.session?.name) {
    data=next; slim=false;
    if (discardDialog.open) discardDialog.close();
    if (modal.open) modal.close();
    render();
  }
});
const xmlEscape = value => esc(String(value ?? '').replace(/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/g,''));
function zip(files) {
  const encoder = new TextEncoder(), locals = [], directory = [];
  let offset = 0, directorySize = 0;
  const header = (size, fields) => {
    const bytes = new Uint8Array(size), view = new DataView(bytes.buffer);
    fields.forEach(([at,width,value])=>width===2?view.setUint16(at,value,true):view.setUint32(at,value,true));
    return bytes;
  };
  for (const [file,content] of Object.entries(files)) {
    const name = encoder.encode(file), bytes = encoder.encode(content);
    let crc = -1;
    for (const byte of bytes) {
      crc ^= byte;
      for (let bit=0;bit<8;bit++) crc=(crc>>>1)^(-(crc&1)&0xedb88320);
    }
    crc = ~crc;
    locals.push(header(30,[[0,4,0x04034b50],[4,2,20],[12,2,33],[14,4,crc],[18,4,bytes.length],[22,4,bytes.length],[26,2,name.length]]),name,bytes);
    directory.push(header(46,[[0,4,0x02014b50],[4,2,20],[6,2,20],[14,2,33],[16,4,crc],[20,4,bytes.length],[24,4,bytes.length],[28,2,name.length],[42,4,offset]]),name);
    offset += 30+name.length+bytes.length;
    directorySize += 46+name.length;
  }
  const count = Object.keys(files).length;
  const end = header(22,[[0,4,0x06054b50],[8,2,count],[10,2,count],[12,4,directorySize],[16,4,offset]]);
  return new Blob([...locals,...directory,end],{type:'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'});
}
function exportRows() {
  const list = filtered();
  if (!list.length) return;
  const grid = [['金额','收支类型','分类','发生时间','备注'],...list.map(r=>[r.amount/100,types[r.type],cat(r.category)?.name,dateText(r.at),r.note])];
  const lines = grid.map((line,i)=>`<row r="${i+1}">${line.map((value,j)=>{
    const ref = 'ABCDE'[j]+(i+1);
    return typeof value==='number'?`<c r="${ref}"><v>${value}</v></c>`:`<c r="${ref}" t="inlineStr"${j===4?' s="1"':''}><is><t xml:space="preserve">${xmlEscape(value)}</t></is></c>`;
  }).join('')}</row>`).join('');
  const main = 'http://schemas.openxmlformats.org/spreadsheetml/2006/main';
  const rel = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships';
  const rels = 'http://schemas.openxmlformats.org/package/2006/relationships';
  const archive = zip({
    '[Content_Types].xml':'<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>',
    '_rels/.rels':`<Relationships xmlns="${rels}"><Relationship Id="rId1" Type="${rel}/officeDocument" Target="xl/workbook.xml"/></Relationships>`,
    'xl/workbook.xml':`<workbook xmlns="${main}" xmlns:r="${rel}"><sheets><sheet name="收支流水" sheetId="1" r:id="rId1"/></sheets></workbook>`,
    'xl/_rels/workbook.xml.rels':`<Relationships xmlns="${rels}"><Relationship Id="rId1" Type="${rel}/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="${rel}/styles" Target="styles.xml"/></Relationships>`,
    'xl/styles.xml':`<styleSheet xmlns="${main}"><fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyAlignment="1"><alignment wrapText="1"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>`,
    'xl/worksheets/sheet1.xml':`<worksheet xmlns="${main}"><cols><col min="4" max="4" width="23" customWidth="1"/><col min="5" max="5" width="32" customWidth="1"/></cols><sheetData>${lines}</sheetData></worksheet>`
  });
  const link = document.createElement('a');
  link.href = URL.createObjectURL(archive);
  link.download = book().name+'_流水导出_'+stamp().slice(0,10).replaceAll('-','')+'.xlsx';
  link.click();
  setTimeout(()=>URL.revokeObjectURL(link.href),1000);
  toast('已导出 '+list.length+' 条流水');
}
save();
render();
