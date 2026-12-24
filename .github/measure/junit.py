import sys,glob,xml.etree.ElementTree as E,collections,re,os
root=sys.argv[1]
cls=[];mod=collections.defaultdict(lambda:[0,0.0,0]);cases=[]
for f in glob.glob(root+'/**/test-results/**/*.xml',recursive=True):
    m=re.sub(r'/build/.*','',os.path.relpath(f,root)); t=E.parse(f).getroot()
    n=int(t.get('tests'));s=float(t.get('time'));cls.append((s,n,m,t.get('name').split('.')[-1]))
    mod[m][0]+=n;mod[m][1]+=s;mod[m][2]+=1
    for c in t.iter('testcase'): cases.append((float(c.get('time')),m,c.get('classname').split('.')[-1],c.get('name')))
print('TOTAL tests',sum(c[1] for c in cls),'classes',len(cls),'secs',round(sum(c[0] for c in cls)))
for m,v in sorted(mod.items(),key=lambda x:-x[1][1]): print(f"{v[1]:7.1f}s {v[0]:4} tests {v[2]:3} classes {m}")
print('--- classes');[print(f"{s:6.1f}s {n:4} {m} {c}") for s,n,m,c in sorted(cls,reverse=True)[:80]]
print('--- cases');[print(f"{s:6.1f}s {m} {c}.{n}") for s,m,c,n in sorted(cases,reverse=True)[:60]]
b=[0]*6
for s,*_ in cases: b[0 if s<.05 else 1 if s<.2 else 2 if s<.5 else 3 if s<1 else 4 if s<3 else 5]+=1
print('hist <50ms,<200ms,<500ms,<1s,<3s,>3s',b)
