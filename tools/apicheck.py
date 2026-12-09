#!/usr/bin/env python3
"""
Checks the app's Kotlin against the real public API listings of androidx (from the androidx GitHub mirror).
 - every non-wildcard `import androidx...` must exist
 - every call to a library function (not preceded by a dot) must match an overload: named arguments exist, no missing required ones,
   no too many positional ones (a trailing lambda counts as the last parameter)
 - `SomethingDefaults.member` must exist on that class
It cannot check types, only names and counts. Run: apicheck.py <androidx checkout> <app src dir>...
"""
import re, sys, os, glob, collections

AX = sys.argv[1]
SRC = sys.argv[2:]

# (module api dir, preferred api file glob order) -- older beta first so a symbol must exist in the one we ship with
MODULES = {
  'compose/material3/material3/api': ['1.5.0-beta01.txt'],
  'compose/foundation/foundation/api': ['1.10.0-beta02.txt', '1.9.0-beta01.txt'],
  'compose/foundation/foundation-layout/api': ['1.9.0-beta01.txt'],
  'compose/ui/ui/api': ['1.10.0-beta02.txt', '1.9.0-beta01.txt'],
  'compose/ui/ui-graphics/api': ['1.9.0-beta01.txt'],
  'compose/ui/ui-text/api': ['1.9.0-beta01.txt'],
  'compose/ui/ui-unit/api': ['1.9.0-beta01.txt'],
  'compose/ui/ui-geometry/api': ['1.9.0-beta01.txt'],
  'compose/animation/animation/api': ['1.9.0-beta01.txt'],
  'compose/animation/animation-core/api': ['1.9.0-beta01.txt'],
  'compose/runtime/runtime/api': ['1.9.0-beta01.txt'],
  'glance/glance/api': ['1.1.0-beta02.txt', 'current.txt'],
  'glance/glance-appwidget/api': ['1.1.0-beta02.txt', 'current.txt'],
  'glance/glance-material3/api': ['1.1.0-beta02.txt', 'current.txt'],
  'activity/activity-compose/api': ['current.txt'],
  'compose/runtime/runtime-saveable/api': ['current.txt'],
  'activity/activity/api': ['current.txt'],
  'activity/activity-ktx/api': ['current.txt'],
}

def split_top(s, sep=','):
    out, depth, cur = [], 0, ''
    for ch in s:
        if ch in '<([': depth += 1
        elif ch in '>)]': depth -= 1
        if ch == sep and depth == 0: out.append(cur); cur = ''
        else: cur += ch
    if cur.strip(): out.append(cur)
    return out

class Index:
    def __init__(self):
        self.classes = {}            # fqcn -> set(member names)
        self.pkg_syms = collections.defaultdict(set)   # package -> top-level names (classes + top-level functions/props)
        self.funcs = collections.defaultdict(list)     # simple name -> [(pkg, params[(name,optional)], is_ext)]
        self.defaults_members = collections.defaultdict(set)  # simple class name -> members
    def load(self, path, label):
        pkg = None; cls = None
        for line in open(path, errors='ignore'):
            line = line.rstrip('\n')
            m = re.match(r'package ([\w.]+)', line)
            if m: pkg = m.group(1); continue
            line = re.sub(r'(?:@[\w.]+(?:\((?:[^()]|\([^()]*\))*\))?\s+)+(?=(?:public|protected|abstract|final|sealed|static|private|internal))', '', line) if re.match(r'\s*@', line) and not re.match(r'\s*(method|property|field|ctor)\b', line) else line
            m = re.match(r'\s*(?:public |protected )?(?:(?:final|abstract|sealed|open|static|data|enum|inline|value|fun) )*(?:class|interface|object|enum class|enum|@interface) ([\w.]+)', line)
            if m and '{' in line:
                cls = m.group(1); self.pkg_syms[pkg].add(cls.split('.')[0]); self.defaults_members[cls.split('.')[-1]]  # touch
                self.classes[(pkg, cls)] = set()
                continue
            if line.strip() == '}': continue
            m = re.match(r'\s*(method|property|field|ctor)\b(.*)', line)
            if not m or cls is None: continue
            kw, body = m.group(1), m.group(2)
            if '@BytecodeOnly' in body or '@InaccessibleFromKotlin' in body: continue
            # member name
            mm = re.search(r'\b([A-Za-z_][\w$]*)\s*\((.*)\)\s*(?:throws [\w., ]+)?;?\s*$', body)
            if kw in ('property', 'field'):
                pm = re.search(r'([\w]+);?\s*$', body)
                if pm:
                    self.pkg_syms[pkg].add(pm.group(1))
                    self.classes.setdefault((pkg, cls), set()).add(pm.group(1)); self.defaults_members[cls.split('.')[-1]].add(pm.group(1))
                continue
            if mm:
                name, params = mm.group(1), mm.group(2)
                is_ctor = (kw == 'ctor')
                self.classes.setdefault((pkg, cls), set()).add(name); self.defaults_members[cls.split('.')[-1]].add(name)
                if cls.endswith('Kt') or ' static ' in body or is_ctor:
                    plist = []
                    for p in split_top(params):
                        p = p.strip()
                        if not p: continue
                        opt = p.startswith('optional ')
                        p = re.sub(r'^(optional )', '', p)
                        p = re.sub(r'@\w+(\([^)]*\))?\s*', '', p)
                        parts = p.rsplit(' ', 1)
                        pname = parts[1] if len(parts) == 2 and re.fullmatch(r'[a-z_]\w*', parts[1]) else None
                        plist.append((pname, opt, p))
                    self.funcs[name].append((pkg, plist, label))
                    self.pkg_syms[pkg].add(name)
                    if name.startswith(('get', 'set')) and len(name) > 3:
                        self.pkg_syms[pkg].add(name[3:]); self.pkg_syms[pkg].add(name[3].lower() + name[4:])
idx = Index()
for mod, files in MODULES.items():
    for f in files:
        p = os.path.join(AX, mod, f)
        if os.path.exists(p): idx.load(p, f"{mod.split('/')[-2]}:{f}")
        else:
            q = os.path.join(AX, mod, 'current.txt')
            if os.path.exists(q): idx.load(q, f"{mod.split('/')[-2]}:current"); print("  (using current.txt for", mod, "; no", f, ")")
            else: print("  (missing api file:", p, ")")

# ------------------------------------------------------------------ the app
def files():
    for d in SRC:
        for root, _, fs in os.walk(d):
            for f in fs:
                if f.endswith('.kt'): yield os.path.join(root, f)

app_funcs = set(); app_names = set()
for root, _, fs in os.walk(os.path.join(os.path.dirname(SRC[0].rstrip('/')), '..', '..', '..', '..', 'core')) if False else []: pass
srcs = {}
for f in files():
    t = open(f).read(); srcs[f] = t
    app_funcs |= set(re.findall(r'\bfun\s+(?:<[^>]+>\s*)?(?:[\w.<>?]+\.)?(\w+)\s*\(', t))
    app_names |= set(re.findall(r'\b(?:class|object|interface|typealias|val|var)\s+(\w+)', t))
    app_names |= set(re.findall(r'^\s*([A-Z]\w*)\s*[,;(]?\s*$|^\s*([A-Z]\w*)\s*[,;(]', t, re.M) and [x for pair in re.findall(r'^\s*([A-Z]\w*)\s*(?:[,;(]|$)', t, re.M) for x in [pair]])

def strip_comments_strings(t):
    t = re.sub(r'/\*.*?\*/', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), t, flags=re.S)
    t = re.sub(r'//[^\n]*', '', t)
    t = re.sub(r'"(?:\\.|[^"\\\n])*"', '""', t)
    return t

ANDROID_ONLY = {'dynamicLightColorScheme','dynamicDarkColorScheme'}
KNOWN_OTHER = {'OptIn','DragHandle','Pair','Triple','IntArray','FloatArray','Regex','Exception','IllegalStateException','IllegalArgumentException','StringBuilder','Random','Intent','Color','Size','Offset','Density','Duration','Instant','Handler','Looper','Bundle','Locale','Result','Array','List','Map','Set','Throwable','Unit','Comparator','Thread','Runnable'}
problems = []
INFIX = {'toString','toInt','toLong','toFloat','toDouble','format','plus','minus','times','div','get','set','invoke','copy','equals','hashCode','coerceAtLeast','coerceAtMost','coerceIn','togetherWith','using','to','and','or','shl','shr','until','downTo','step','with','onFocusChanged','isEmpty'}
def parse_call(t, start):
    """t[start] == '('; return (args list, index after ')', trailing_lambda)"""
    depth, i, cur, args = 0, start, '', []
    while i < len(t):
        ch = t[i]
        if ch in '([{': depth += 1
        elif ch in ')]}': depth -= 1
        if depth == 0 and ch == ')':
            if cur.strip(): args.append(cur)
            j = i + 1
            while j < len(t) and t[j] in ' \t\n': j += 1
            trailing = t[j] == '{' if j < len(t) else False
            return args, i + 1, trailing
        if depth == 1 and ch == ',' : args.append(cur); cur = ''
        elif not (depth == 1 and i == start): cur += ch
        i += 1
    return None, i, False

for f, raw in srcs.items():
    t = strip_comments_strings(raw)
    line_of = lambda pos: t.count('\n', 0, pos) + 1
    imported = {}
    wild = set()
    for m in re.finditer(r'^import\s+([\w.]+)(\.\*)?(?:\s+as\s+(\w+))?\s*$', t, re.M):
        full, star, alias = m.group(1), m.group(2), m.group(3)
        if not full.startswith('androidx.'): continue
        if star: wild.add(full); continue
        pkg, name = full.rsplit('.', 1)
        imported[alias or name] = (pkg, name)
        if pkg not in idx.pkg_syms: continue
        ok = name in idx.pkg_syms.get(pkg, set()) or any(name in mem for (p, c), mem in idx.classes.items() if f"{p}.{c}" == pkg)
        if not ok and name not in ANDROID_ONLY:
            problems.append((f, line_of(m.start()), f"import not found in API: {full}"))
    all_imported = {m.group(3) or m.group(1).rsplit('.',1)[-1] for m in re.finditer(r'^import\s+([\w.]+)(\.\*)?(?:\s+as\s+(\w+))?\s*$', t, re.M) if not m.group(2)}
    visible_pkgs = {p for p, n in imported.values()} | wild
    # delegated state: `val x by state` needs getValue (and `var x by` also setValue) imported
    rt_all = 'androidx.compose.runtime' in wild
    for m in re.finditer(r'\b(val|var)\s+\w+(?:\s*:\s*[\w<>?.]+)?\s+by\s+(?!lazy\b|viewModels|activityViewModels)', t):
        need = ['getValue'] + (['setValue'] if m.group(1) == 'var' else [])
        for n in need:
            if n not in all_imported and not rt_all:
                problems.append((f, line_of(m.start()), f"`by` delegate needs import androidx.compose.runtime.{n}"))
    # names used with no import: a class or function from an API listing that this file never imports (the compiler's "Unresolved reference")
    code = '\n'.join(l for l in t.split('\n') if not l.startswith('import ') and not l.startswith('package '))
    seen_missing = set()
    for m in re.finditer(r'(?<![\w.])([A-Z][A-Za-z0-9]*)\b', code):
        name = m.group(1)
        if len(name) < 2: continue
        ls = code.rfind('\n', 0, m.start()) + 1
        before = code[ls:m.start()]
        after = code[m.end():code.find('\n', m.end()) if code.find('\n', m.end()) >= 0 else len(code)]
        if re.search(r'\b(val|var|object|class|interface|fun|typealias|enum class|data class)\s+$', before): continue   # being declared here
        if not before.strip() and re.match(r'\s*[,(;{]|\s*$', after): continue                                      # an enum entry
        if name in seen_missing or name in all_imported or name in app_names or name in app_funcs or name in KNOWN_OTHER: continue
        pk = [p for p, syms in idx.pkg_syms.items() if name in syms and p.startswith('androidx.')]
        if not pk or any(p in wild for p in pk) or any(w not in idx.pkg_syms for w in wild): continue   # a wildcard from a package with no listing may hold it
        seen_missing.add(name)
        problems.append((f, code.count('\n', 0, m.start()) + 1, f"{name} is used but not imported (it lives in {pk[0]})"))
    # calls
    for m in re.finditer(r'(?<![\w])(\.?)([A-Za-z_]\w*)\s*(?:<[^<>()]*>)?\s*\(', t):
        name = m.group(2)
        dotted = m.group(1) == '.' or (m.start(2) > 0 and t[m.start(2) - 1] == '.')   # a member (Defaults.Name(...)) is not a stock top-level call
        if name in app_funcs or name in app_names: continue
        if name not in idx.funcs:
            if (not dotted and name[0].isupper() and 'androidx.compose.material3' in wild and name not in all_imported
                    and not any(c == name for (p, c) in idx.classes) and name not in KNOWN_OTHER):
                problems.append((f, line_of(m.start()), f"{name}( is not in any API listing and is not defined or imported here (a newer or missing stock API?)"))
            continue
        if name in INFIX: continue
        if dotted and not all(o[1] and o[1][0][0] is None for o in idx.funcs[name]): continue   # a dotted call is only checked for pure extension functions
        if name in ('if','for','when','while','return','remember','mutableStateOf','listOf','mapOf','setOf','maxOf','minOf','repeat','key','lazy','check','require','with','run','also','let','apply'):
            continue
        if False: continue
        # only functions from packages this file can see (imported symbol or wildcard)
        cands = [(pkg, pl, lab) for (pkg, pl, lab) in idx.funcs[name]
                 if (name in imported and imported[name][0] == pkg) or pkg in wild or pkg == None]
        if not cands: continue
        args, end, trailing = parse_call(t, m.end() - 1)
        if args is None: continue
        ls=t.rfind('\n',0,m.start())+1
        if re.match(r'\s*(?:\w+\s+)*(?:class|object)\b',t[ls:m.start()]) or ' : ' in t[ls:m.start()] and 'class ' in t[ls:m.start()]: trailing=False
        named = []; npos = 0
        for a in args:
            am = re.match(r'\s*(\w+)\s*=(?!=)', a)
            if am: named.append(am.group(1))
            elif a.strip(): npos += 1
        total_pos = npos + (1 if trailing else 0)
        best = None
        errs = []
        for pkg, plist, lab in cands:
            pl = list(plist)
            if pl and pl[0][0] is None: pl = pl[1:]            # the extension receiver
            pl = [p for p in pl if p[0] is not None]          # hidden parameters (Continuation)
            names = [p[0] for p in pl]
            if any(n and n not in names for n in named): errs.append(f"{lab}: no parameter among {names}"); continue
            if total_pos > len(pl) and not any('...' in p[2] or '[]' in p[2] for p in pl): errs.append(f"{lab}: too many arguments ({total_pos} > {len(pl)})"); continue
            # positional args fill the first params in order
            filled = set(names[:npos]) | set(named)
            if trailing: filled.add(names[-1])
            missing = [p[0] for p in pl if not p[1] and p[0] not in filled]
            # named args that duplicate positional
            if missing: errs.append(f"{lab}: missing required {missing}"); continue
            best = True; break
        if not best:
            problems.append((f, line_of(m.start()), f"{name}(named={named}, positional={npos}{'+lambda' if trailing else ''}) fits no overload; " + ' | '.join(errs[:3])))
    # Defaults members
    for m in re.finditer(r'\b([A-Z]\w*(?:Defaults|Shapes|Tokens))\.([A-Za-z_]\w*)', t):
        cn, mem = m.group(1), m.group(2)
        if cn in app_names: continue
        if cn in idx.defaults_members:
            if mem not in idx.defaults_members[cn]:
                problems.append((f, line_of(m.start()), f"{cn}.{mem} does not exist (has: {sorted(idx.defaults_members[cn])[:12]}...)"))
    # MaterialTheme.typography.x / colorScheme.x / shapes.x
    for m in re.finditer(r'\btypography\.(\w+)', t):
        if m.group(1) not in idx.defaults_members.get('Typography', set()) and idx.defaults_members.get('Typography'):
            problems.append((f, line_of(m.start()), f"typography.{m.group(1)} not in Typography"))
    for m in re.finditer(r'\b(?:cs|colorScheme)\.(\w+)', t):
        mem = m.group(1)
        if idx.defaults_members.get('ColorScheme') and mem not in idx.defaults_members['ColorScheme'] and not mem.startswith('copy'):
            problems.append((f, line_of(m.start()), f"colorScheme.{mem} not in ColorScheme"))

for f, ln, msg in sorted(problems):
    print(f"{os.path.relpath(f)}:{ln}: {msg}")
print(f"\n{len(problems)} problem(s) found across {len(srcs)} files")
sys.exit(1 if problems else 0)
