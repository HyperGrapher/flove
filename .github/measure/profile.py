import re,glob,collections,html,sys
f=sorted(glob.glob('build/reports/profile/*.html'))[-1]
t=open(f).read()
def secs(s):
    x=0.0
    for v,u in re.findall(r'([\d.]+)(h|m|s)',s): x+=float(v)*{'h':3600,'m':60,'s':1}[u]
    return x
summ=re.search(r'<div class="tab" id="tab0">(.*?)</div>',t,re.S).group(1)
for a,b in re.findall(r'<td>(.*?)</td>\s*<td class="numeric">(.*?)</td>',summ): print('SUMMARY',a,b)
rows=re.findall(r'<td class="(?:indentPath|)">(:[^<]*)</td>\s*<td class="numeric">([^<]*)</td>\s*<td>([^<]*)</td>',t)
by=collections.Counter();n=collections.Counter()
for p,d,o in rows:
    k=p.split(':')[-1]; 
    if o in('','(total)') and o=='(total)': continue
    by[k]+=secs(d); n[k]+=1
print('--- by task type (sum of task seconds)')
for k,v in by.most_common(30): print(f'{v:8.1f}s x{n[k]:<3} {k}')
print('--- top tasks')
for p,d,o in sorted((r for r in rows if r[2]!='(total)'),key=lambda r:-secs(r[1]))[:50]: print(f'{secs(d):8.1f}s {p} {o}')
