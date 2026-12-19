"""Compare the project's complete optimization switch with the same programs and input."""
import csv
import pathlib
import re
import shutil
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
HERE = pathlib.Path(__file__).resolve().parent
MARS = ROOT / 'tools' / 'MARS2025+.jar'
INPUTS = {
    '01_ctfe': '',
    '02_loop_arithmetic': '1000\n17\n',
    '03_inline': '1000\n',
    '04_division': '1000\n-500\n',
    '05_array': '100\n',
    '06_branch': '100\n',
    '07_recursive_runtime': '20\n',
}


def run(command, cwd, data='', timeout=90):
    result = subprocess.run(list(map(str, command)), cwd=cwd, input=data,
                            text=True, capture_output=True, timeout=timeout, check=True)
    return result.stdout, result.stderr


def build_variant(work, enabled):
    variant = work / ('on' if enabled else 'off')
    src = variant / 'src'
    shutil.copytree(ROOT / 'src', src, ignore=shutil.ignore_patterns('*.class', '*.zip'))
    setting = src / 'util' / 'Setting.java'
    text = setting.read_text()
    text, count = re.subn(r'(FINE_TUNING\s*=\s*)(true|false)',
                          lambda match: match.group(1) + str(enabled).lower(), text)
    assert count == 1
    setting.write_text(text)
    classes = variant / 'classes'
    classes.mkdir()
    run(['javac', '-encoding', 'UTF-8', '-d', classes, *sorted(src.rglob('*.java'))], variant)
    return classes


def evaluate(work, name, data, classes, label, expected):
    cwd = work / f'{name}-{label}'
    cwd.mkdir()
    outputs = cwd / 'outputs'
    outputs.mkdir()
    shutil.copy2(HERE / f'{name}.sy', cwd / 'testfile.txt')
    compiler_out, _ = run(['java', '-cp', classes, 'Compiler'], cwd)
    if (outputs / 'error.txt').exists():
        raise RuntimeError((outputs / 'error.txt').read_text())
    static_cost = int(re.search(r'total count is:\s*(\d+)', compiler_out).group(1))
    stdout, stderr = run(['java', '-jar', MARS, 'nc', 'me', 'ic', 'ae2', 'se3',
                          '20000000', outputs / 'mips.txt'], cwd, data)
    statistics = (cwd / 'InstructionStatistics.txt').read_text()
    cycles = float(re.search(r'Final Cycle:\s*([\d.]+)', statistics).group(1))
    count = re.search(r'(?m)^\s*(\d+)\s*$', stderr)
    # MARS may place instruction count on standard error when 'me' is set.
    if not count:
        lines = stdout.strip().splitlines()
        if len(lines) < 2 or not lines[-1].isdigit():
            raise RuntimeError(f'Cannot read instruction count: stdout={stdout!r}, stderr={stderr!r}')
        instructions = int(lines.pop())
        stdout = '\n'.join(lines)
    else:
        instructions = int(count.group(1))
    if stdout.strip() != expected:
        raise RuntimeError(f'{name} {label}: expected {expected!r}, got {stdout!r}; stderr={stderr!r}')
    return instructions, cycles, static_cost


def main():
    rows = []
    with tempfile.TemporaryDirectory(prefix='sysy-benchmark-') as directory:
        work = pathlib.Path(directory)
        off = build_variant(work, False)
        on = build_variant(work, True)
        for name, data in INPUTS.items():
            reference = work / f'{name}.c'
            reference.write_text('#include <stdio.h>\nint getint(void){int x;scanf("%d",&x);return x;}\n' +
                                 (HERE / f'{name}.sy').read_text())
            executable = work / name
            run(['clang', '-std=c99', '-O0', '-o', executable, reference], work)
            expected = run([executable], work, data)[0].strip()
            before = evaluate(work, name, data, off, 'off', expected)
            after = evaluate(work, name, data, on, 'on', expected)
            row = [name, data.strip().replace('\n', ' '), expected, before[0], after[0],
                   before[1], after[1], round(before[1] / after[1], 3), before[2], after[2]]
            rows.append(row)
            print(row, flush=True)
    with (HERE / 'results.csv').open('w', newline='') as file:
        writer = csv.writer(file, lineterminator='\n')
        writer.writerow(['case', 'input', 'output', 'instructions_off', 'instructions_on',
                         'cycles_off', 'cycles_on', 'cycle_speedup', 'static_cost_off', 'static_cost_on'])
        writer.writerows(rows)


if __name__ == '__main__':
    main()
