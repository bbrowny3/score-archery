#!/usr/bin/env python3
"""Version-independent orchestration: prepare -> crossval -> fit all -> infer -> archive."""
import argparse,datetime,json,subprocess,sys,shutil
from pathlib import Path

def main():
    p=argparse.ArgumentParser()
    p.add_argument('--labels',type=Path,default=Path('.'),help='folder containing impact_annotations.json and labeled originals')
    p.add_argument('--test',type=Path,default=Path('的サンプル'),help='folder containing photos for visual inspection')
    p.add_argument('--epochs',type=int,default=60)
    p.add_argument('--folds',type=int,default=5)
    p.add_argument('--size',type=int,default=160)
    args=p.parse_args()
    root=Path(__file__).resolve().parent
    labels=args.labels.resolve();test=args.test.resolve()
    if not (labels/'impact_annotations.json').is_file():p.error(f'annotation JSON missing: {labels / "impact_annotations.json"}')
    dataset=labels/'impact_dataset'
    scripts=['prepare_impact_dataset.py','cross_validate_impacts.py','train_impacts_multi.py','infer_impacts_multi.py','train_impacts_v2.py']
    for x in scripts:
        if not (root/x).is_file():p.error('Required script is missing: '+str(root/x))
    run=root/'pipeline_runs'/datetime.datetime.now().strftime('%Y%m%d_%H%M%S')
    run.mkdir(parents=True,exist_ok=False)
    log=run/'pipeline.log'
    def execute(title,command):
        print('\n==',title,'==',flush=True)
        with log.open('a',encoding='utf-8') as f:
            f.write('\n== '+title+' ==\n'+' '.join(str(v) for v in command)+'\n')
            proc=subprocess.Popen(command,cwd=str(root),stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,encoding='utf-8',errors='replace')
            for line in proc.stdout:
                print(line,end='',flush=True);f.write(line)
            code=proc.wait()
        if code:raise RuntimeError(f'{title} failed (exit code {code}). Log: {log}')
    def collect(fromdir,todir):
        if fromdir.exists():shutil.copytree(fromdir,todir,dirs_exist_ok=True)
    try:
        execute('1/4 Prepare labeled data',[sys.executable,str(root/'prepare_impact_dataset.py'),'--folder',str(labels)])
        execute('2/4 Cross-validation (held-out labels)',[sys.executable,str(root/'cross_validate_impacts.py'),'--dataset',str(dataset),'--epochs',str(args.epochs),'--folds',str(args.folds),'--size',str(args.size)])
        execute('3/4 Fit final model on ALL labels',[sys.executable,str(root/'train_impacts_multi.py'),'--dataset',str(dataset),'--epochs',str(args.epochs),'--size',str(args.size)])
        if test.is_dir():
            execute('4/4 Predict sample photos (visual inspection)',[sys.executable,str(root/'infer_impacts_multi.py'),'--input',str(test),'--model',str(dataset/'experiment_v2'/'model.pth'),'--output',str(run/'predictions')])
        else:
            print('4/4 SKIP: test folder missing:',test)
        collect(dataset/'cross_validation',run/'cross_validation')
        collect(dataset/'experiment_v2',run/'training')
        (run/'settings.json').write_text(json.dumps({'labels':str(labels),'test':str(test),'epochs':args.epochs,'folds':args.folds,'crop_size':args.size},ensure_ascii=False,indent=2),encoding='utf-8')
        print('\n完了。結果フォルダ:',run)
        print('正解データに対するCV誤差:',run/'cross_validation'/'summary.json')
        print('予測の目視確認:',run/'predictions')
    except Exception as e:
        print('\n異常終了:',e,'\nログ:',log,file=sys.stderr)
        raise SystemExit(1)
if __name__=='__main__':main()
