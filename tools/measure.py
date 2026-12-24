"""실행 중인 앱의 CPU와 메모리를 재서 0단계 기준과 비교한다."""
import argparse
import csv
import os
import subprocess
import sys
import time

CPU_LIMIT = 1.0
MB_LIMIT = 250
INTERVAL = 60


def parse_cpu_time(text):
    seconds = 0.0
    for part in text.strip().split(':'):
        seconds = seconds * 60 + float(part)
    return seconds


def summarize(samples):
    (start, cpu_start, _), (end, cpu_end, mb_last) = samples[0], samples[-1]
    cpu = round((cpu_end - cpu_start) / (end - start) * 100, 2)
    mb_max = max(mb for _, _, mb in samples)
    return {'cpu_percent': cpu, 'mb_max': mb_max, 'mb_last': mb_last, 'ok': cpu < CPU_LIMIT and mb_max < MB_LIMIT}


def read(pid):
    """누적 CPU 초와 메모리 MB. 프로세스가 없으면 None."""
    if os.name == 'nt':
        script = f'$p = Get-Process -Id {pid} -ErrorAction Stop; "$($p.CPU.ToString([cultureinfo]::InvariantCulture)) $($p.WorkingSet64)"'
        command, unit = ['powershell', '-NoProfile', '-Command', script], 1024 * 1024
    else:
        command, unit = ['ps', '-o', 'time=,rss=', '-p', str(pid)], 1024
    result = subprocess.run(command, capture_output=True, text=True)
    fields = result.stdout.split()
    if result.returncode or len(fields) != 2:
        return None
    return parse_cpu_time(fields[0]), round(int(fields[1]) / unit)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--pid', type=int, required=True)
    parser.add_argument('--minutes', type=int, default=60)
    parser.add_argument('--out', required=True)
    args = parser.parse_args()
    samples, start = [], time.monotonic()
    with open(args.out, 'w', newline='', encoding='utf-8') as fh:
        writer = csv.writer(fh)
        writer.writerow(['seconds', 'cpu_seconds', 'mb'])
        for i in range(args.minutes + 1):
            time.sleep(max(0.0, start + i * INTERVAL - time.monotonic()))
            sample = read(args.pid)
            if sample is None:
                break
            samples.append((round(time.monotonic() - start), *sample))
            writer.writerow(samples[-1])
            fh.flush()
    finished = len(samples) == args.minutes + 1
    if len(samples) > 1:
        print(summarize(samples))
    if not finished:
        print('측정이 끝나기 전에 프로세스가 종료됨', file=sys.stderr)
    return 0 if finished and summarize(samples)['ok'] else 1


if __name__ == '__main__':
    sys.exit(main())
