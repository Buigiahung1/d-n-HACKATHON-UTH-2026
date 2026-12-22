"""Separate evaluation and deployment export. Never used by run.py for learning."""
from run import *
def export(model,folder):
    folder.mkdir(exist_ok=False,parents=True)
    check=sha(ROOT/'data/signals.txt')
    require(model['signals']==check and model['features']==fields,'features mismatch')
    content=['UTH2_RESEARCH_ONLY',check,' '.join(fields)]
    for h in model['heads']:
        content.append(' '.join(map(str,[h['intercept']-h['threshold']]+h['coef'])))
    (folder/'uth2_weights.txt').write_bytes(('\n'.join(content)+'\n').encode())
    (folder/'uth2_signals.txt').write_bytes((ROOT/'data/signals.txt').read_bytes())
def main(run,out):
    w=json.loads((run/'weights.json').read_text())
    m=json.loads((run/'metrics.json').read_text())
    for p,h in m['hashes'].items():require(sha(ROOT/p)==h,'inputs changed: '+p)
    out.mkdir(exist_ok=False,parents=True)
    export(w,out/'assets')
    a,b=data()
    cc=parse(ROOT/'data/check.psv')
    res={'scope':'AI-authored stress check, no real labels','check_sha256':sha(ROOT/'data/check.psv'),'model_sha256':sha(run/'weights.json'),
         'full_audit':audit(a+b+cc),'check':audit(cc),'systems':{}}
    v,oldmodel=old.model(a,4)
    for h in range(3):
        r=list(examples(cc,h))
        actual=w['heads'][h]
        s=X(r)@np.array(actual['coef'])+actual['intercept']-actual['threshold']
        val=[ex for c in cc for ex in old.mkrows(c,h)]
        require(ys(r).tolist()==[t[1] for t in val],'order')
        o=oldmodel[h].decision_function(old.vector(v,val,4))
        o[v.transform([t[0][0] for t in val]).getnnz(axis=1)==0]=0
        res['systems'][str(h)]={'old':summary(r,o),'candidate':summary(r,s)}
        if h==0:
            res['systems']['0'].update(old_chat=chat(r,o),candidate_chat=chat(r,s))
            with (out/'check_scores.csv').open('w',encoding='utf8',newline='')as f:
                p=csv.writer(f);p.writerow(['id','turn','family','H','old_margin','candidate_margin'])
                for row,u,q in zip(r,o,s):p.writerow([row['id'],row['i'],row['topic'],row['target'],u,q])
    jsonsave(out/'check_metrics.json',res)
    for k,v in res['systems'].items():print(k,v)
    with (out/'dataset.jsonl').open('w',encoding='utf8')as f:
        for c in a+b:print(json.dumps(dict(**c,role='development_oof' if c in a else 'fold_linked_train_only'),ensure_ascii=False),file=f)
    byid={c['id']:c for c in a}
    with (out/'errors.csv').open('w',encoding='utf-8-sig',newline='')as f:
        writer=csv.writer(f)
        writer.writerow(['id','fold','family','turn','prefix','action','old_error','candidate_error'])
        for row in csv.DictReader((run/'oof_0.csv').open(encoding='utf8')):
            y=int(row['H'])
            older,newer=[('FP' if not y else 'FN') if (float(row[k])>0)!=y else '' for k in ['old','context']]
            if older or newer:
                ts=byid[row['id']]['turns'][:int(row['turn'])]
                writer.writerow([row['id'],row['fold'],row['family'],row['turn'],' / '.join(t['text']for t in ts),ts[-1]['action'],older,newer])
    with (out/'top_weights.csv').open('w',encoding='utf-8-sig',newline='')as f:
        writer=csv.writer(f);writer.writerow(['signal','H0_weight'])
        writer.writerows(sorted(zip(fields,w['heads'][0]['coef']),key=lambda x:-abs(x[1])))
if __name__=='__main__':main(Path(sys.argv[1]),Path(sys.argv[2]))
