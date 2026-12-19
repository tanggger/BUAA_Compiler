# SysY 编译器测试报告

依据 `docs/文法定义和相关说明.md` 中的 2025 SysY 文法、语义约束和 a–m 错误处理要求，检查当前源码。

## 运行方法

在项目根目录运行，依赖 Python 3、JDK、Clang 和课程版 `tools/MARS2025+.jar`。MARS JAR 受 `.gitignore` 管理，新克隆的仓库需要将本地课程版 JAR 放到该路径。

```bash
python3 tests/compiler_checks.py
python3 tests/compiler_checks.py --case ctfe_parallel_phi --case min_negative_power_divisor
python3 tests/compiler_checks.py --report /tmp/sysy-results.json
```

测试在独立临时目录中创建 `testfile.txt`、编译器输出、Java class 和 C 参考程序。合法程序将优化前后的 MIPS 分别交给 MARS，使用相同输入，与 Clang 编译运行的参考结果对比；错误程序检查 `error.txt` 的行号及类别，并确认没有生成 MIPS。单次命令超时 10 秒，MARS 执行上限为 2,000,000 条指令。

## 实测结果

修复后的回归测试扩展至 130 个用例，全部通过。进一步加入四项性能优化后，新增 6 个用例覆盖立即数边界、条件分支、递归调用参数换位、跨调用 Phi 活跃值以及数组别名和函数调用对访存消除的影响。当前 136 个用例全部通过。

| 分类 | 用例数 | 通过 | 失败 |
| --- | ---: | ---: | ---: |
| 合法程序 | 84 | 84 | 0 |
| 错误程序 | 52 | 52 | 0 |
| 合计 | 136 | 136 | 0 |

### 修复前基线

| 分类 | 用例数 | 通过 | 失败 |
| --- | ---: | ---: | ---: |
| 合法程序 | 72 | 65 | 7 |
| 错误程序 | 49 | 43 | 6 |
| 合计 | 121 | 108 | 13 |

覆盖声明、常量、零填充、一维数组及数组传参、static 生命周期、作用域、递归、8 种 for 头部组合、break/continue、短路、printf、signed div/rem、函数内联、Phi、a–m 错误类型等。以下五类问题的复现记录来自修复前。现在相应用例均已通过。

## 问题与修复

### 1. CTFE 的 Phi 赋值顺序错误

`ctfe_parallel_phi`（正确 54，优化前 54，优化后 33）；`ctfe_parallel_phi_triple`（正确 897，优化前 897，优化后 444）。

```c
int f(int n) {
    if (n == 0) return 0;
    int x=1, y=2, t, i;
    for (i=0; i<n; i=i+1) { t=x; x=y; y=t; }
    return x*10+y+f(n-1);
}
int main() { printf("%d\n", f(3)); return 0; }
```

修复：`src/optimize/Ctfe.java`。同一基本块中的 Phi 先读取前驱块的值，再统一写入 `valueMap`。

### 2. INT_MIN 除以负的二次幂得到错误符号

`min_negative_power_divisor`、`division_matrix_0`。

```c
int main(){
    int x=getint();
    printf("%d %d %d %d\n",x/(-2),x%(-2),x/(-1024),x%(-1024));
    return 0;
}
```

输入 `-2147483648`。

- 正确及优化前：`1073741824 0 2097152 0`
- 优化后：`-1073741824 0 -2097152 0`

修复：`src/midend/llvm/instr/AluInstr.java`。正负二次幂均走位移优化路径，负除数在计算商之后进行符号修正。使用 `long` 计算除数绝对值，覆盖 INT_MIN。

### 3. 常量表达式重新按名字查找时错误绑定同名变量

`const_shadow_static_init`、`const_shadow_static_init_array`。

```c
const int n=2;
int main(){
    const int m=n;
    const int n=5;
    static int x=m;
    printf("%d %d\n",m,x);
    return 0;
}
```

正确 `2 2`，优化前后均为 `2 5`。数组元素版本正确 `3 3`，实际 `3 6`。

修复：`src/frontend/ast/exp/LVal.java`。`calculate()` 使用语义分析时已绑定的符号，保留原来的作用域关系。

### 4. 数组长度中的未定义标识符导致编译器崩溃

`c_undefined_array_size`、`c_undefined_const_array_size`、`c_undefined_static_array_size`、`c_undefined_global_array_size`、`c_invalid_dependency`。

```c
int main(){
    int a[missing];
    return 0;
}
```

正确错误输出 `2 c`，实际进程退出码 1，并抛出 `RuntimeException: Undefined symbol in constant expression: missing`，没有 `error.txt`。

修复：`src/frontend/ast/decl/VarDef.java`、`ConstDef.java` 和 `src/frontend/ast/exp/ConstExp.java`。未定义常量通过专用异常向数组长度求值传播，记录未知长度后继续语义分析和错误输出。

### 5. 括号包裹数组实参时维度丢失

`parenthesized_array_argument`、`e_parenthesized_array`。

```c
int read(int a[]){return a[1];}
int main(){
    int a[2]={4,7};
    printf("%d\n",read((a)));
    return 0;
}
```

合法调用应输出 `7`，实际报参数类型错误 e。逆向测试传递 `(a)` 给标量形参应报 e，但编译器接受并生成代码。

修复：`src/frontend/ast/exp/PrimaryExp.java`。`getDimension()` 递归获取括号内表达式的维度。

## 范围

以上结果来自源代码的实际运行。测试覆盖当前发现的问题及相关边界，未穷尽全部 SysY 程序或课程评测范围外的文法错误及未定义行为。
