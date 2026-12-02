    const noteStatuses=[['TODO','未处理'],['IN_PROGRESS','处理中'],['ON_HOLD','保留中'],['DONE','已完成'],['NOTE','仅记录']];
    const noteRanges=[['ALL','全部'],['PENDING','待办'],['MEMOS','备忘'],['DONE','完成']];
    const noteSorts=[['PRIORITY','默认优先级'],['RECORDED','记入日期'],['DUE','期限'],['UPDATED','最后更新时间']];
    const noteDeadlines=[['ANY','不限'],['NONE','无期限'],['OVERDUE','超期'],['TODAY','今日'],['SOON','7 日内'],['CUSTOM','指定区间']];
    const noteName=(items,key)=>items.find(([value])=>value===key)?.[1]||'';
    const noteAuthors=[{id:'self',name:'本人',order:0,archived:false}];
    const noteCategories=[{id:'daily',name:'生活',order:0,archived:false,defaultHidden:false},{id:'work',name:'工作',order:1,archived:false,defaultHidden:true}];
    const noteCategoryIds=()=>['',...noteCategories.map(category=>category.id)];
    const defaultNoteCategories=()=>['',...noteCategories.filter(category=>!category.defaultHidden).map(category=>category.id)];
    const selectedNoteCategories=scope=>scope===null?defaultNoteCategories():scope==='all'?noteCategoryIds():scope;
    const sameNoteCategories=(a,b)=>a.length===b.length&&a.every(id=>b.includes(id));
    const noteOptions=domain=>domain==='author'?noteAuthors:noteCategories;
    const noteOption=(domain,id)=>noteOptions(domain).find(item=>item.id===id);
    const notePreferences={author:'self',range:'ALL',sort:'PRIORITY',completed:false,overview:true};
    let nextDemoNoteId=0;
    const demoNoteId=()=>`demo-note-${++nextDemoNoteId}`;
    const notesDemo=[
      {id:'n1',title:'续办借书证',content:'带上有效证件，周三前去图书馆。',recorded:'2026-11-16T09:41',due:'2026-11-16',status:'IN_PROGRESS',pinned:false,author:'self',category:'daily'},
      {id:'n2',title:'整理出行清单',content:'确认车票和住宿\n带上充电器',recorded:'2026-11-17T09:21',due:'2026-11-20',status:'TODO',pinned:true,author:'self',category:''},
      {id:'n3',title:'',content:'好用的周末菜单\n番茄汤和烤蘑菇',recorded:'2026-11-17T08:41',due:'',status:'NOTE',pinned:false,author:'self',category:'daily'},
      {id:'n4',title:'归档会议纪要',content:'已归档到工作文件夹。',recorded:'2026-11-17T08:10',due:'2026-11-15',status:'DONE',pinned:false,author:'self',category:'work'},
    ];
    const blankNoteFilter=()=>({due:'ANY',from:'',to:'',dueFrom:'',dueTo:'',status:null,author:null,category:null,pinned:false,query:''});
    const noteList={range:null,sort:null,search:false,homeDeadline:false,filter:blankNoteFilter(),draft:null,editing:null,id:null,returnPage:'notes',domain:'author',option:null,confirmation:null};
    const noteFilterActive=(filter=noteList.filter)=>!sameNoteCategories(selectedNoteCategories(filter.category),defaultNoteCategories())
      ||JSON.stringify({...filter,query:'',category:null})!==JSON.stringify(blankNoteFilter());
    const resetNoteSession=()=>Object.assign(noteList,{range:null,sort:null,search:false,homeDeadline:false,filter:blankNoteFilter()});
    const noteListQueryKey=()=>JSON.stringify([noteList.range??notePreferences.range,noteList.sort??notePreferences.sort,noteList.filter]);
    const notePending=n=>n.status!=='NOTE'&&n.status!=='DONE';
    const noteInRange=(status,range)=>({ALL:notePreferences.completed||status!=='DONE',PENDING:notePending({status}),MEMOS:status==='NOTE',DONE:status==='DONE'})[range];
    const compatibleNoteStatuses=()=>noteStatuses.filter(([status])=>noteInRange(status,noteList.range??notePreferences.range));
    const noteAllowsOverdue=range=>range==='ALL'||range==='PENDING';
    function normalizeNoteFilter(rangeChanged=false){
      const {filter}=noteList,range=noteList.range??notePreferences.range;
      if(filter.status?.length&&!filter.status.some(status=>noteInRange(status,range)))filter.status=null;
      if((rangeChanged&&noteList.homeDeadline)||(filter.due==='OVERDUE'&&!noteAllowsOverdue(range))){
        Object.assign(filter,{due:'ANY',dueFrom:'',dueTo:''});
        noteList.homeDeadline=false;
      }
    }
    const noteOverdue=n=>notePending(n)&&!!n.due&&n.due<demoToday;
    const noteSoon=n=>n.due>=demoToday&&n.due<='2026-11-23';
    const noteTitle=n=>n.title||n.content.split(/\r?\n/).find(line=>line.trim())?.trim()||'';
    const noteSummary=n=>{
      const lines=n.content.split(/\r?\n/).map(line=>line.trim()).filter(Boolean);
      return (lines[0]===noteTitle(n)?lines.slice(1):lines).join(' ');
    };
    const noteRank=n=>noteOverdue(n)?0:notePending(n)?n.due?1:2:n.status==='NOTE'?3:4;
    const noteCompare=(sort,a,b)=>{
      const byDue=()=> (a.due||'9999-12-32').localeCompare(b.due||'9999-12-32');
      const recorded=b.recorded.localeCompare(a.recorded)||a.id.localeCompare(b.id);
      if(sort==='DUE')return byDue()||recorded;
      if(sort==='UPDATED')return (b.updated||b.recorded).localeCompare(a.updated||a.recorded)||recorded;
      if(sort==='RECORDED')return recorded;
      return Number(b.pinned)-Number(a.pinned)||noteRank(a)-noteRank(b)||(noteRank(a)===1?byDue():0)||recorded;
    };
    const notesVisible=()=>{
      const {range,sort,filter:f}=noteList, selected=range??notePreferences.range, q=f.query.trim().toLowerCase();
      const within=(value,min,max)=>(!min||value>=min)&&(!max||value<=max);
      const due=n=>({ANY:true,NONE:!n.due,OVERDUE:noteOverdue(n),TODAY:n.due===demoToday,SOON:noteSoon(n),CUSTOM:!!n.due&&within(n.due,f.dueFrom,f.dueTo)})[f.due];
      const categories=selectedNoteCategories(f.category);
      return notesDemo.filter(n=>noteInRange(n.status,selected)
        &&[n.title,n.content].some(text=>text.toLowerCase().includes(q))&&within(n.recorded.slice(0,10),f.from,f.to)&&due(n)
        &&(!f.status||f.status.includes(n.status))&&(!f.author||f.author.includes(n.author))
        &&categories.includes(n.category)&&(!f.pinned||n.pinned))
        .sort((a,b)=>noteCompare(sort??notePreferences.sort,a,b));
    };
    const noteDueText=n=>n.due?(noteOverdue(n)?'超期 · ':'期限 ')+n.due:'无期限';
    const noteShortDate=date=>date&&date.startsWith(demoToday.slice(0,5))?date.slice(5):date;
    const noteAction=(action,label,glyph='',css='ks-choice')=>`<button type="button" class="${css} cursor-interaction" data-note-action="${action}">${glyph?icon(glyph):''}${label}</button>`;
    function noteOverview(){
      if(!notePreferences.overview)return '';
      const categories=defaultNoteCategories();
      const pending=notesDemo.filter(n=>notePending(n)&&categories.includes(n.category)), attention=pending.filter(n=>n.pinned||noteOverdue(n)||noteSoon(n))
        .sort((a,b)=>noteCompare('PRIORITY',a,b)).slice(0,3);
      return `<section class="ks-home-card" aria-label="记事概览">
        <div class="ks-row ks-home-card-heading"><h3>记事概览</h3>${noteAction('pending','查看记事','chevron-right','ks-text-btn')}</div>
        <div class="ks-choices">${noteAction('overdue','超期 '+pending.filter(noteOverdue).length)}${noteAction('soon','7 日内 '+pending.filter(noteSoon).length)}${noteAction('pending','待完成 '+pending.length)}</div>
        ${attention.length?attention.map(n=>`<button type="button" class="ks-setting ks-setting-link" data-note-id="${n.id}"><span>${escapeText(noteTitle(n))}<small class="ks-note">${noteDueText(n)}</small></span>${icon('chevron-right')}</button>`).join(''):'<p class="ks-home-empty">暂无需要关注的待办</p>'}
        ${noteAction('new','新增记事','plus','ks-primary ks-full')}</section>`;
    }
    function notesTabs(){
      const active=noteList.range??notePreferences.range;
      const filterActive=noteFilterActive();
      const searchLabel=noteList.search&&!noteList.filter.query?'收起搜索':'搜索记事';
      return `<div class="ks-notes-tabbar" data-notes-tabbar>
        <div class="ks-notes-tabbar-row">
          <div class="ks-tabs ks-notes-tabs" aria-label="记事范围">${noteRanges.map(([value,label])=>`<button type="button" data-note-range="${value}" aria-pressed="${value===active}">${label}</button>`).join('')}</div>
          <span class="ks-notes-tabbar-sep" aria-hidden="true"></span>
          <div class="ks-notes-compact-actions" data-notes-compact-actions inert>
            <button type="button" class="ks-notes-plain-btn" aria-label="${searchLabel}" data-note-action="search">${icon('search')}</button>
            <button type="button" class="ks-notes-plain-btn ${filterActive?'ks-filter-active':''}" aria-label="筛选记事" aria-pressed="${filterActive}" data-note-action="filter">${icon('list-filter')}${filterActive?'<span class="ks-filter-dot" aria-hidden="true"></span>':''}</button>
          </div>
        </div>
      </div>`;
    }
    function notesSortBar(){
      const filterActive=noteFilterActive()||!!noteList.filter.query;
      return `${noteList.search||noteList.filter.query?`<div class="ks-notes-search-wrap"><input type="search" class="ks-control" data-note-search aria-label="搜索标题或内容" placeholder="搜索标题或内容" value="${escapeText(noteList.filter.query)}"></div>`:''}
        <div class="ks-notes-collapsible"><div class="ks-note-toolbar"><div data-note-clear ${filterActive?'':'hidden'}>${noteAction('clear','清除筛选','x','ks-text-btn')}</div>
          <button type="button" class="ks-text-btn" aria-label="记事排序 · ${noteName(noteSorts,noteList.sort??notePreferences.sort)}" data-select-open="note-sort">${icon('arrow-down-wide-narrow')}${noteName(noteSorts,noteList.sort??notePreferences.sort)}</button></div></div>`;
    }
    function attachNotesScroll(position, collapsed, compact){
      const list=phone.querySelector('[data-note-results]');
      if(!list)return;
      const parts=[...phone.querySelectorAll('.ks-notes-screen .ks-notes-collapsible')];
      const tabbar=phone.querySelector('[data-notes-tabbar]');
      const compactActions=phone.querySelector('[data-notes-compact-actions]');
      const headerActions=phone.querySelectorAll('.ks-notes-screen .ks-top [data-note-action]');
      const fab=phone.querySelector('.ks-list-add-fab');
      const searchOpen=!!(noteList.search||noteList.filter.query);
      let sizes=[],height=0,previous=position;
      if(searchOpen)collapsed=0;
      const layout=()=>{
        const ratio=height?Math.min(1,Math.max(0,collapsed/height)):0;
        const visible=1-ratio;
        const actionAlpha=Math.min(1,Math.max(0,(ratio-0.35)/0.65));
        const compactActive=ratio>=0.5;
        parts.forEach((part,i)=>{
          part.style.height=`${sizes[i]*visible}px`;
          part.inert=visible===0;
        });
        if(tabbar){
          tabbar.style.setProperty('--ks-notes-action-alpha',String(actionAlpha));
          tabbar.classList.toggle('ks-notes-compact-active',compactActive);
        }
        if(compactActions)compactActions.inert=!compactActive;
        headerActions.forEach(btn=>{btn.inert=compactActive;});
        fab?.classList.toggle('ks-fab-compact',compact);
      };
      const measure=()=>{
        sizes=parts.map(part=>part.firstElementChild.offsetHeight);
        height=sizes.reduce((sum,size)=>sum+size,0);
        collapsed=searchOpen?0:Math.min(height,collapsed);
        layout();
      };
      measure();
      list.scrollTop=position;
      previous=list.scrollTop;
      list.addEventListener('scroll',()=>{
        const current=list.scrollTop,delta=current-previous;
        if(!delta)return;
        if(!searchOpen)collapsed=current<=0?0:Math.min(height,Math.max(0,collapsed+delta));
        compact=current>0;
        layout();
        previous=list.scrollTop;
      },{passive:true});
      const observer=new ResizeObserver(()=>{
        if(!list.isConnected){observer.disconnect();return;}
        measure();
        previous=list.scrollTop;
      });
      parts.forEach(part=>observer.observe(part.firstElementChild));
      if(fab)forwardListAddFabScroll(fab,list);
    }
    function pageNotes(){
      return `<div class="ks-record-list ks-list-add-fab-space" data-note-results>${noteResults()}</div>`;
    }
    function noteResults(){
      const visible=notesVisible();
      const filtered=noteFilterActive()||!!noteList.filter.query;
      const empty=filtered?'没有符合条件的记事':(noteList.range??notePreferences.range)==='ALL'?'暂无记事':`暂无${noteName(noteRanges,noteList.range??notePreferences.range)}事项`;
      return visible.map(n=>{
        const done=n.status==='DONE';
        const overdue=noteOverdue(n);
        const statusNote=n.status==='IN_PROGRESS'||n.status==='ON_HOLD'?noteName(noteStatuses,n.status):'';
        const category=escapeText(noteOption('category',n.category)?.name||'未分类');
        const dueClass=overdue?'ks-note-due-overdue':done?'ks-note-due-done':'ks-note-due-normal';
        const author=escapeText(noteOption('author',n.author)?.name||'');
        const recorded=`${noteShortDate(n.recorded.slice(0,10))} ${n.recorded.slice(11)}`;
        return `<article class="ks-record ks-note-card ${done?'ks-note-done':''}">
          <span class="ks-note-lead">${n.status==='NOTE'?icon('notebook-pen'):`<input type="checkbox" data-note-toggle="${n.id}" aria-label="${done?'恢复为未处理':'完成记事'}" ${done?'checked':''}>`}</span>
          <button type="button" class="ks-note-card-body" data-note-id="${n.id}">
            <span class="ks-note-row-top">
              <strong class="ks-note-title">${escapeText(noteTitle(n))}</strong>
              ${n.pinned?`<span class="ks-note-pin" aria-label="已置顶">${icon('pin')}</span>`:''}
              <span class="ks-note-chevron" aria-hidden="true">${icon('chevron-right')}</span>
            </span>
            <span class="ks-note-row-mid">
              <span class="ks-note-cat">${category}${statusNote?` · <span class="${n.status==='IN_PROGRESS'?'ks-note-in-progress':''}">${statusNote}</span>`:''}</span>
              ${n.due?`<span class="ks-note-due ${dueClass}">${icon('calendar-days')}${noteShortDate(n.due)}</span>`:''}
            </span>
            <small class="ks-note-meta-line">${author} · ${recorded}</small>
          </button></article>`;
      }).join('')||`<p class="ks-home-empty">${empty}</p>`;
    }
    function pageNoteDetail(){
      const n=notesDemo.find(item=>item.id===noteList.id);
      if(!n)return '<p class="ks-home-empty">记事已不存在</p>';
      return `<div class="ks-form">
        <section class="ks-money-card">${n.title?`<h3>${escapeText(n.title)}</h3>`:''}<p class="ks-note-full">${escapeText(n.content)}</p></section>
        <section class="ks-money-card ks-form"><span class="ks-note">记入 ${n.recorded.replace('T',' ')}</span><span class="ks-note">记入者 · ${escapeText(noteOption('author',n.author)?.name||'')}</span>
          <span class="ks-note">分类 · ${escapeText(noteOption('category',n.category)?.name||'未分类')}</span><span class="ks-note">状态 · ${noteName(noteStatuses,n.status)}</span><span class="ks-note">${noteDueText(n)}</span></section>
        <div class="ks-choices">${noteAction('edit','编辑记事','pencil')}${noteAction('pin',n.pinned?'取消置顶':'置顶')}${n.status==='NOTE'?'':noteAction('toggle',n.status==='DONE'?'恢复为未处理':'标记完成')}</div>
        ${noteAction('delete','删除记事','trash-2','ks-delete-btn')}</div>`;
    }
    const noteCheck=(name,label,checked)=>`<label class="ks-selection-option"><span class="ks-selection-copy">${label}</span><input type="checkbox" name="${name}" ${checked?'checked':''}></label>`;
    function pageNoteForm(){
      const n=noteList.editing;
      const choice=(key,label,value)=>`<button type="button" class="ks-note-form-row" data-select-open="note-${key}">${label}<span class="ks-note-form-value">${escapeText(value)}${icon('chevron-down')}</span></button>`;
      return `<form data-note-form><div class="ks-note-form-body">
        <section class="ks-money-card ks-note-form-card">
          <label><span class="ks-label">标题（选填）</span><input class="ks-control" name="title" value="${escapeText(n.title)}"></label>
          <label><span class="ks-label">内容（必填）</span><textarea class="ks-control" name="content" rows="3" required>${escapeText(n.content)}</textarea></label>
        </section>
        <section class="ks-money-card ks-note-properties">
          ${choice('category','分类',noteOption('category',n.category)?.name||'未分类')}
          ${choice('status','状态',noteName(noteStatuses,n.status))}
          <div class="ks-note-form-row"><label for="ks-note-due">期限</label><span class="ks-note-form-value">
            ${n.due?'':'<span>无期限</span>'}<input id="ks-note-due" type="date" name="due" value="${n.due}" ${n.due?'':'class="ks-note-no-deadline"'}>
            ${n.due?'<button type="button" class="ks-icon-btn" data-note-action="clear-due" aria-label="清空期限">'+icon('x')+'</button>':''}
          </span></div>
        </section>
        <section class="ks-money-card ks-note-properties">
          <div class="ks-note-form-row ks-note-recorded"><span>记入日期时间</span><span class="ks-note-form-value">
            <input aria-label="记入日期" type="date" name="date" value="${n.recorded.slice(0,10)}" required>
            <input aria-label="记入时间" type="time" name="time" value="${n.recorded.slice(11)}" required>
          </span></div>
          ${choice('author','记入者',noteOption('author',n.author)?.name||'请选择')}
          <label class="ks-note-form-row"><span>置顶</span><input type="checkbox" name="pinned" ${n.pinned?'checked':''}></label>
        </section>
        </div>${formFooter(saveButton('保存'))}</form>`;
    }
    function noteSelection(kind){
      const n=noteList.editing;
      const options=(domain,selected,activeOnly=true)=>noteOptions(domain).filter(o=>!activeOnly||!o.archived||o.id===selected).map(o=>[o.id,o.name,o.archived?'已停用':'']);
      return {
        'note-sort':['记事排序',noteSorts,noteList.sort??notePreferences.sort],
        'note-author':['选择记入者',options('author',notesDemo.find(o=>o.id===n?.id)?.author),n?.author],
        'note-category':['选择分类',[['','未分类'],...options('category',notesDemo.find(o=>o.id===n?.id)?.category)],n?.category],
        'note-status':['选择状态',noteStatuses,n?.status],
        'note-default-author':['选择默认记入者',options('author'),notePreferences.author],
        'note-default-range':['选择默认显示范围',noteRanges,notePreferences.range],
        'note-default-sort':['选择默认排序',noteSorts,notePreferences.sort],
      }[kind];
    }
    function noteFilterPanel(){
      const f=noteList.draft;
      const dates=(a,b,label)=>`<div class="ks-note-dates"><label><span class="ks-label">${label}开始</span><input class="ks-control" type="date" name="${a}" value="${f[a]}"></label>
        <label><span class="ks-label">${label}结束</span><input class="ks-control" type="date" name="${b}" value="${f[b]}"></label></div>`;
      const categories=selectedNoteCategories(f.category);
      const group=(key,label,items)=>`<div class="ks-selection-group-heading"><span>${label}</span><button type="button" data-note-group="${key}" data-note-all="true" class="ks-text-btn">全选</button><button type="button" data-note-group="${key}" class="ks-text-btn">全不选</button></div>
        ${items.map(([id,name,detail])=>selectionCheck(name,`name="${key}" value="${id}"`,key==='category'?categories.includes(id):!f[key]||f[key].includes(id),detail)).join('')}`;
      const body=`<div class="ks-form"><strong>记入日期范围</strong>${dates('from','to','记入')}<strong>期限</strong><div class="ks-choices">
        ${noteDeadlines.filter(([key])=>key!=='OVERDUE'||noteAllowsOverdue(noteList.range??notePreferences.range)).map(([key,label])=>`<button type="button" class="ks-choice" data-note-deadline="${key}" aria-pressed="${f.due===key}">${label}</button>`).join('')}</div>
        ${f.due==='CUSTOM'?dates('dueFrom','dueTo','期限'):''}</div>
        ${group('status','状态',compatibleNoteStatuses())}${group('category','分类',[['','未分类'],...noteCategories.map(o=>[o.id,o.name,o.archived?'已停用':''])])}
        ${group('author','记入者',noteAuthors.map(o=>[o.id,o.name,o.archived?'已停用':'']))}${noteCheck('pinned','仅置顶',f.pinned)}`;
      return selectionPanel('筛选记事',body,`<p class="ks-error" role="alert"></p><div class="ks-choices">${noteAction('reset-filter','重置条件')}${saveButton('应用筛选')}</div>`,{form:true,attrs:'data-note-filter'});
    }
    function pageNoteSettings(){
      const link=(label,action,glyph)=>`<button type="button" class="ks-setting ks-setting-link" data-note-action="${action}">${icon(glyph)}<span>${label}</span>${icon('chevron-right')}</button>`;
      return `<div class="ks-form"><div class="ks-settings">${link('记事分类','categories','tags')}${link('记入者','authors','notebook-pen')}</div>
        ${selectionControl('note-default-author','默认记入者',noteOption('author',notePreferences.author)?.name)}
        ${selectionControl('note-default-range','默认显示范围',noteName(noteRanges,notePreferences.range))}
        ${selectionControl('note-default-sort','默认排序',noteName(noteSorts,notePreferences.sort))}
        <div class="ks-settings" data-note-preferences>${settingToggle('completed','在「全部」显示已完成',notePreferences.completed)}
        ${settingToggle('overview','首页显示记事概览',notePreferences.overview)}</div></div>`;
    }
    const noteDomainLabel=()=>noteList.domain==='author'?'记入者':'记事分类';
    function pageNoteVocabulary(){
      const list=[...noteOptions(noteList.domain)].sort((a,b)=>a.order-b.order||a.id.localeCompare(b.id));
      return `<div class="ks-form">${list.length?`<div class="ks-settings">${list.map(o=>`<button type="button" data-note-option="${o.id}" class="ks-setting ks-setting-link"><span>${escapeText(o.name)}${o.archived?'<small class="ks-note">已停用</small>':''}</span>${o.defaultHidden?`<span class="ks-note-hidden-icon" role="img" aria-label="默认隐藏">${icon('eye-off')}</span>`:''}${icon('chevron-right')}</button>`).join('')}</div>`:`<p class="ks-home-empty">暂无${noteDomainLabel()}</p>`}
        ${noteAction('new-option','新增'+noteDomainLabel(),'plus','ks-primary ks-full')}</div>`;
    }
    function pageNoteOption(){
      const o=noteList.option;
      return `<form class="ks-form" data-note-option-form><label><span class="ks-label">名称</span><input name="name" class="ks-control" required placeholder="输入名称" value="${escapeText(o.name)}"></label>
        <label><span class="ks-label">排序（数字越小越靠前）</span><input type="number" min="0" max="2147483647" name="order" class="ks-control" value="${o.order}" placeholder="留空使用原有顺序或追加到末尾"></label>
        ${settingToggle('archived','停用',o.archived)}
        ${noteList.domain==='category'?`${settingToggle('defaultHidden','默认隐藏',o.defaultHidden)}<small class="ks-note">该分类的记事默认不在列表中显示，可通过筛选手动查看。</small>`:''}${o.id?'<small class="ks-note">已有记事会保留此引用</small>':''}${formFooter(saveButton('保存'))}</form>`;
    }
    function captureNote(){
      const form=phone.querySelector('[data-note-form]');
      if(form){
        const {title,content,date,time,due,pinned}=form.elements;
        Object.assign(noteList.editing,{title:title.value,content:content.value,recorded:date.value+'T'+time.value,due:due.value,pinned:pinned.checked});
      }
      const filter=phone.querySelector('[data-note-filter]');
      if(filter&&noteList.draft){
        const {from,to,dueFrom,dueTo,pinned}=filter.elements;
        Object.assign(noteList.draft,{from:from.value,to:to.value,dueFrom:dueFrom?.value||'',dueTo:dueTo?.value||'',pinned:pinned.checked});
        for(const key of ['status','author']){
          const inputs=[...filter.querySelectorAll(`[name="${key}"]`)];
          noteList.draft[key]=inputs.every(option=>option.checked)?null:inputs.filter(option=>option.checked).map(option=>option.value);
        }
        const chosen=[...filter.querySelectorAll('[name=category]:checked')].map(option=>option.value);
        if(!sameNoteCategories(chosen,selectedNoteCategories(noteList.draft.category))){
          noteList.draft.category=sameNoteCategories(chosen,defaultNoteCategories())?null:
            sameNoteCategories(chosen,noteCategoryIds())?'all':chosen;
        }
      }
      const options=phone.querySelector('[data-note-option-form]');
      if(options){
        const {name,order,archived,defaultHidden}=options.elements;
        Object.assign(noteList.option,{name:name.value,order:order.value,archived:archived?.checked??false,defaultHidden:defaultHidden?.checked});
      }
    }
    function openNoteForm(original){
      noteList.formReturn=state.page;
      noteList.editing=original?{...original}:{id:'',title:'',content:'',recorded:demoToday+'T09:41',due:'',author:notePreferences.author,category:'',status:'TODO',pinned:false};
      noteList.baseline=JSON.stringify(noteList.editing);
      state.page='note-form';
    }
    const nextNoteOrder=options=>Math.min(2147483647,Math.max(-1,...options.map(i=>i.order))+1);
    function chooseNote(kind,value){
      const keys={'note-author':'author','note-category':'category','note-status':'status'};
      if(keys[kind])noteList.editing[keys[kind]]=value;
      else if(kind==='note-sort')noteList.sort=value;
      else if(kind==='note-default-author')notePreferences.author=value;
      else if(kind==='note-default-range'&&value!==notePreferences.range){
        const previous=noteList.range??notePreferences.range;
        notePreferences.range=value;noteList.range=null;
        normalizeNoteFilter(previous!==value);
      }
      else if(kind==='note-default-sort'){notePreferences.sort=value;noteList.sort=null;}
    }
    function noteBack(){
      const dirty=state.page==='note-form'&&JSON.stringify(noteList.editing)!==noteList.baseline ||
        state.page==='note-option'&&JSON.stringify(noteList.option)!==noteList.baseline;
      if(dirty)noteList.confirmation='discard';
      else leaveNotePage();
      render();
    }
    function leaveNotePage(){
      state.page=({'note-settings':'settings','note-vocabulary':'note-settings','note-option':'note-vocabulary','note-form':noteList.formReturn,'note-detail':noteList.returnPage})[state.page];
    }
    function noteConfirmation(){
      const deleting=noteList.confirmation==='delete';
      const title=deleting?'确认删除':'放弃未保存的更改？';
      return `<div class="ks-modal-overlay ks-delete-overlay"><section class="ks-delete-sheet" role="alertdialog" aria-modal="true" aria-label="${title}">
        <h3>${title}</h3><div class="ks-period-actions">${noteAction('cancel-confirm',deleting?'取消':'继续编辑')}${noteAction('accept-confirm',deleting?'确认删除':'放弃更改','','ks-primary')}</div></section></div>`;
    }
    function toggleNoteDone(note){
      note.status=note.status==='DONE'?'TODO':'DONE';
      note.updated=new Date().toISOString();
    }
    function handleNoteClick(button){
      const {noteAction:action,noteRange:range,noteId:id,noteOption:option,noteDeadline:due,noteGroup:group,noteAll:all}=button.dataset;
      const current=notesDemo.find(n=>n.id===noteList.id);
      if(range){
        if(range===(noteList.range??notePreferences.range))return true;
        noteList.range=range;
        normalizeNoteFilter(true);
      }
      else if(id){
        const card=button.closest('.ks-note-card');
        recordOrigin=card?{page:state.page,noteId:id}:null;entrance=visible(card)?rect(card):null;
        noteList.id=id;noteList.returnPage=state.page;state.page='note-detail';
      }
      else if(due){if(due!==noteList.draft.due)Object.assign(noteList.draft,{due,dueFrom:'',dueTo:''});}
      else if(group)noteList.draft[group]=all?(group==='category'?'all':null):[];
      else if(option!==undefined||action==='new-option'){
        const original=noteOption(noteList.domain,option);
        noteList.option=original?{...original,order:String(original.order)}:{id:'',name:'',order:String(nextNoteOrder(noteOptions(noteList.domain))),archived:false,defaultHidden:noteList.domain==='category'?false:undefined};
        noteList.baseline=JSON.stringify(noteList.option);
        state.page='note-option';
      }else if(action){
        switch(action){
          case 'new':openNoteForm(null);break;
          case 'edit':openNoteForm(current);break;
          case 'pin':current.pinned=!current.pinned;current.updated=new Date().toISOString();break;
          case 'toggle':toggleNoteDone(current);break;
          case 'delete':noteList.confirmation='delete';break;
          case 'cancel-confirm':noteList.confirmation=null;break;
          case 'accept-confirm':
            if(noteList.confirmation==='delete')notesDemo.splice(notesDemo.indexOf(current),1);
            noteList.confirmation=null;leaveNotePage();break;
          case 'settings':state.page='note-settings';break;
          case 'authors':case 'categories':noteList.domain=action==='authors'?'author':'category';state.page='note-vocabulary';break;
          case 'filter':noteList.draft=structuredClone(noteList.filter);break;
          case 'reset-filter':noteList.draft=blankNoteFilter();break;
          case 'clear':noteList.filter=blankNoteFilter();noteList.homeDeadline=false;break;
          case 'search':{
            const collapsed=!!phone.querySelector('.ks-notes-compact-active');
            noteList.search=collapsed?true:!noteList.search||!!noteList.filter.query;
            render();
            phone.querySelector(noteList.search?'[data-note-search]':'.ks-top [data-note-action=search]')?.focus({preventScroll:true});
            return true;
          }
          case 'clear-due':noteList.editing.due='';break;
          case 'overdue':case 'soon':case 'pending':
            noteList.range='PENDING';noteList.homeDeadline=action!=='pending';noteList.filter={...blankNoteFilter(),due:action==='pending'?'ANY':action.toUpperCase()};state.page='notes';break;
        }
      }else return false;
      render();
      return true;
    }
    function handleNoteSubmit(form){
      const error=message=>{form.querySelector('.ks-error').textContent=message;return true;};
      captureNote();
      if(form.matches('[data-note-form]')){
        const n=noteList.editing;
        if(!n.content.trim())return error('请填写记事内容');
        n.title=n.title.trim();
        n.updated=new Date().toISOString();
        if(n.id)Object.assign(notesDemo.find(o=>o.id===n.id),n);
        else {n.id=demoNoteId();notesDemo.push(n);}
        leaveNotePage();
      }else if(form.matches('[data-note-filter]')){
        const f=noteList.draft;
        if((f.from&&f.to&&f.from>f.to)||(f.dueFrom&&f.dueTo&&f.dueFrom>f.dueTo))return error('开始日期不能晚于结束日期');
        if(['due','dueFrom','dueTo'].some(key=>f[key]!==noteList.filter[key]))noteList.homeDeadline=false;
        noteList.filter=f;normalizeNoteFilter();noteList.draft=null;
      }else if(form.matches('[data-note-option-form]')){
        const o=noteList.option,options=noteOptions(noteList.domain);
        const name=o.name.trim();
        if(!name)return error('请填写名称');
        if(noteList.domain==='category'&&name==='未分类')return error('“未分类”是保留名称');
        if(options.some(item=>item.id!==o.id&&item.name.normalize('NFC').toLowerCase()===name.normalize('NFC').toLowerCase()))return error('已有同名项目');
        if(o.archived&&noteList.domain==='author'&&!options.some(item=>item.id!==o.id&&!item.archived))return error('至少保留一个可用记入者');
        const original=noteOption(noteList.domain,o.id);
        const item={id:o.id||demoNoteId(),name,order:o.order!==''?Number(o.order):original?.order??nextNoteOrder(options),archived:o.archived,defaultHidden:o.defaultHidden};
        if(original)Object.assign(original,item);else options.push(item);
        if(o.archived&&noteList.domain==='author'&&o.id===notePreferences.author)notePreferences.author=[...options].sort((a,b)=>a.order-b.order||a.id.localeCompare(b.id)).find(a=>!a.archived).id;
        leaveNotePage();
      }else return false;
      render();
      return true;
    }
