"""Differential checks for the course SysY compiler (Python 3, javac, clang, MARS)."""
import argparse
import concurrent.futures
import json
import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
MARS = ROOT / 'tools' / 'MARS2025+.jar'


def main_code(body):
    return 'int main(){\n' + body + '\nreturn 0;\n}\n'


VALID = {
    'minimal': (main_code('printf("hello\\n");'), ''),
    'declarations': ('''const int c=2,d=c+3; int g, h=7;
int main(){int x=3,y=x+c; int z; z=y*d; printf("%d %d %d\\n",z,g,h);return 0;}''', ''),
    'global_const_arrays': ('''const int a[4]={9,2}; const int n=a[1]+2;
int b[n]={a[0],a[2]}; int g[4];
int main(){printf("%d %d %d %d %d\\n",a[3],b[0],b[1],b[3],g[2]);return 0;}''', ''),
    'local_partial_array': (main_code('int a[5]={7,8}; const int c[4]={3}; printf("%d %d %d %d\\n",a[0],a[4],c[0],c[3]);'), ''),
    'empty_initializers': (main_code('int a[3]={}; const int b[2]={}; printf("%d %d\\n",a[2],b[1]);'), ''),
    'local_const_index': (main_code('const int a[3]={1,2,3}; int i=getint(); printf("%d\\n",a[i]);'), '2\n'),
    'array_alias': ('''void mutate(int a[],int b[]){a[0]=4; b[1]=a[0]+3;return;}
int main(){int x[3]={1,2,3};mutate(x,x);printf("%d %d %d\\n",x[0],x[1],x[2]);return 0;}''', ''),
    'array_forward': ('''int read(int a[],int i){return a[i];} int relay(int b[],int i){return read(b,i);}
int main(){int a[4]={3,5,7,9}; int i=getint(); printf("%d\\n",relay(a,i));return 0;}''', '3\n'),
    'array_write_in_loop': ('''void set(int a[],int n){int i;for(i=0;i<n;i=i+1){a[i]=i*i;}return;}
int main(){int a[6];set(a,6);printf("%d %d %d\\n",a[0],a[3],a[5]);return 0;}''', ''),
    'static_counter': ('''int next(){static int n; n=n+1;return n;}
int main(){int a=next();int b=next();int c=next();printf("%d %d %d\\n",a,b,c);return 0;}''', ''),
    'static_array': ('''int f(int i){static int a[3]={4};a[i]=a[i]+1;return a[i];}
int main(){int x=f(0);int y=f(0);int z=f(2);printf("%d %d %d\\n",x,y,z);return 0;}''', ''),
    'static_shadow': ('''int f(){static int x=1;x=x+1;{static int x=10;x=x+2;printf("%d ",x);}return x;}
int main(){int a=f();int b=f();printf("%d %d\\n",a,b);return 0;}''', ''),
    'static_in_loop': (main_code('int i;for(i=0;i<3;i=i+1){static int n=2;n=n+1;printf("%d ",n);}printf("\\n");'), ''),
    'static_distinct_functions': ('''int f(){static int x=1;x=x+2;return x;} int g(){static int x=10;x=x+3;return x;}
int main(){int a=f();int b=g();int c=f();printf("%d %d %d\\n",a,b,c);return 0;}''', ''),
    'shadow': ('''int x=5; int f(int x){{int x=9;printf("%d ",x);}return x;}
int main(){int a=f(3);printf("%d %d\\n",a,x);return 0;}''', ''),
    'function_local_shadow': ('''int f(){return 5;} int main(){int t=f();{int f=9;printf("%d ",f);}printf("%d %d\\n",t,f());return 0;}''', ''),
    'short_circuit': ('''int g=0; int bump(){g=g+1;return g;}
int main(){if(0&&bump()){} if(1||bump()){} if(1&&bump()){} if(0||bump()){} if(1||bump()&&bump()){} printf("%d\\n",g);return 0;}''', ''),
    'short_circuit_runtime': ('''int count; int bump(int x){count=count+1;return x;}
int main(){int x=getint();if(x&&bump(0)||bump(1)){printf("yes ");}printf("%d\\n",count);return 0;}''', '0\n'),
    'short_circuit_runtime_true': ('''int count; int bump(int x){count=count+1;return x;}
int main(){int x=getint();if(x&&bump(0)||bump(1)){printf("yes ");}printf("%d\\n",count);return 0;}''', '1\n'),
    'dangling_else': (main_code('int a=getint();int b=getint();if(a)if(b)printf("A");else printf("B");printf("!\\n");'), '1\n0\n'),
    'relations': (main_code('int a=getint(),b=getint();if(a<b==1)printf("a");if(a>=b)printf("b");if(a!=b&&a<=b)printf("c");if(!a||b>0)printf("d");printf("\\n");'), '3\n7\n'),
    'nested_loops': (main_code('int i,j,s=0;for(i=0;i<4;i=i+1){for(j=0;j<6;j=j+1){if(j==2)continue;if(j==4)break;s=s+i*10+j;}}printf("%d\\n",s);'), ''),
    'for_multi_assign': (main_code('int i,j,s=0;for(i=0,j=5;i<j;i=i+1,j=j-1){s=s+i*10+j;}printf("%d\\n",s);'), ''),
    'for_continue_step': (main_code('int i,j=0;for(i=0;i<5;i=i+1){if(i==2)continue;j=j+i;}printf("%d\\n",j);'), ''),
    'recursion': ('''int fact(int n){if(n<=1)return 1;return n*fact(n-1);}
int main(){int n=getint();printf("%d\\n",fact(n));return 0;}''', '6\n'),
    'recursive_array': ('''int sum(int a[],int n){if(n==0)return 0;return a[n-1]+sum(a,n-1);}
int main(){int a[5]={4,2,7,1,3};printf("%d\\n",sum(a,5));return 0;}''', ''),
    'many_args': ('''int f(int a,int b,int c,int d,int e,int f,int g,int h){return a+2*b+3*c+4*d+5*e+6*f+7*g+8*h;}
int main(){int x=getint();printf("%d\\n",f(x,2,3,4,5,6,7,8));return 0;}''', '9\n'),
    'many_args_recursion': ('''int fun(int n,int a,int b,int c,int d,int e){if(n==0)return a+b+c+d+e;return fun(n-1,a+1,b+2,c+3,d+4,e+5);}
int main(){int n=getint();printf("%d\\n",fun(n,1,2,3,4,5));return 0;}''', '4\n'),
    'inline_phi': ('''int f(int x){int y;if(x>2)y=x+7;else y=x-2;return y*2;}
int main(){int n=getint();int a=f(n);int b=f(n+4);printf("%d %d\\n",a,b);return 0;}''', '1\n'),
    'inline_loop_phi': ('''int f(int n){int i,s=0;for(i=0;i<n;i=i+1){if(i%2==0)s=s+i;else s=s-i;}return s;}
int main(){int n=getint();int a=f(n);int b=f(n+1);printf("%d %d\\n",a,b);return 0;}''', '5\n'),
    'swap_phi': (main_code('int x=1,y=2,t,i,n=getint();for(i=0;i<n;i=i+1){t=x;x=y;y=t;}printf("%d %d\\n",x,y);'), '5\n'),
    'mod_div_sign': (main_code('int x=getint(),y=getint();printf("%d %d %d %d %d %d %d %d\\n",x/3,x%3,x/(-3),x%(-3),x/y,x%y,x/8,x%8);'), '-29\n-5\n'),
    'division_magic': (main_code('int x=getint();printf("%d %d %d %d %d %d %d %d\\n",x/7,x%7,x/10,x%10,x/(-11),x%(-11),x/65537,x%65537);'), '-2147483647\n'),
    'mul_strength': (main_code('int x=getint();printf("%d %d %d %d %d %d\\n",x*0,x*1,x*(-1),x*128,x*7,x*(-9));'), '-1234\n'),
    'global_side_effect': ('''int g=2; int inc(int n){g=g+n;return g;} int read(){return g;}
int main(){int a=read();inc(5);int b=read();printf("%d %d %d\\n",a,b,g);return 0;}''', ''),
    'local_array_runtime_init': (main_code('int x=getint();int a[4]={x,x+1};printf("%d %d %d\\n",a[0],a[1],a[3]);'), '19\n'),
    'array_initializer_calls': ('''int g;int next(){g=g+1;return g;}
int main(){int a[4]={next(),next()};printf("%d %d %d %d\\n",a[0],a[1],a[3],g);return 0;}''', ''),
    'empty_block_expr': ('''void f(){return;} int main(){;{} 3+4;f();printf("done\\n");return 0;}''', ''),
    'comments_string': (main_code('/* multi\nline */ int _a2=3;// line\nprintf("Hi! %d\\n",_a2);'), ''),
    'immediate_signed_boundaries': (main_code('int x=getint();printf("%d %d %d %d %d %d %d %d\\n",x+32767,x+32768,x+(-32768),x+(-32769),x-32768,x-(-32768),32767+x,32767-x);'), '17\n'),
    'branch_zero_and_nonzero': (main_code('int x=getint(),y=getint();if(x==y)printf("E");else printf("N");if(x!=0)printf("A");if(x<0)printf("B");if(x>=0)printf("C");if(y>0)printf("D");if(y<=0)printf("F");printf("\\n");'), '-1\n2\n'),
    'recursive_parameter_permutation': ('''int f(int n,int x,int y,int z){if(n==0)return x+10*y+100*z;int a=f(n-1,y,x,z);return a+x+y+z;}
int main(){int n=getint();printf("%d\\n",f(n,1,2,3));return 0;}''', '5\n'),
    'recursive_call_live_phi': ('''int f(int n){if(n==0)return 2;int x=3,y=5,i;for(i=0;i<n;i=i+1){int t=f(n-1);if(i%2==0)x=x+t;else y=y+t;}return x+y;}
int main(){int n=getint();printf("%d\\n",f(n));return 0;}''', '4\n'),
    'load_forwarding_alias_barrier': ('''int f(int a[],int b[],int i){int x=a[i];int y=a[i];b[i]=9;int z=a[i];return x+y+z;}
int main(){int a[2]={3,4};int i=getint();printf("%d %d\\n",f(a,a,i),a[0]);return 0;}''', '1\n'),
    'load_forwarding_call_barrier': ('''int a[2]={3,4};void f(int n){a[0]=n;return;} int main(){int x=a[0];int y=a[0];int n=getint();f(n);int z=a[0];printf("%d %d %d\\n",x,y,z);return 0;}''', '9\n'),
}

# Optimizer edge cases and evaluation under register pressure.
VALID.update({
    'parenthesized_array_argument': ('''int read(int a[]){return a[1];} int main(){int a[2]={4,7};printf("%d\\n",read((a)));return 0;}''', ''),
    'nested_parenthesized_arguments': ('''int read(int a[],int i){return a[i];} int main(){int a[2]={4,7};printf("%d\\n",read(((a)),((a[0]-3))));return 0;}''', ''),
    'const_shadow_static_init': ('''const int n=2; int main(){const int m=n;const int n=5;static int x=m;printf("%d %d\\n",m,x);return 0;}''', ''),
    'const_shadow_static_init_array': ('''const int a[3]={2,3,4}; int main(){const int m=a[1];const int a[3]={5,6,7};static int x=m;printf("%d %d\\n",m,x);return 0;}''', ''),
    'ctfe_parallel_phi': ('''int f(int n){if(n==0)return 0;int x=1,y=2,t,i;for(i=0;i<n;i=i+1){t=x;x=y;y=t;}return x*10+y+f(n-1);}
int main(){printf("%d\\n",f(3));return 0;}''', ''),
    'ctfe_parallel_phi_triple': ('''int f(int n){if(n==0)return 0;int a=1,b=2,c=3,t,i;for(i=0;i<n;i=i+1){t=a;a=b;b=c;c=t;}return 100*a+10*b+c+f(n-1);}
int main(){printf("%d\\n",f(4));return 0;}''', ''),
    'ctfe_recursive_local_array': ('''int f(int n){int a[3]={n,n+1,n+2};if(n==0)return a[1];return a[2]+f(n-1);}
int main(){printf("%d\\n",f(6));return 0;}''', ''),
    'ctfe_large_recursion': ('''int f(int n){if(n==0)return 0;return 1+f(n-1);}
int main(){printf("%d\\n",f(950));return 0;}''', ''),
    'min_negative_power_divisor': (main_code('int x=getint();printf("%d %d %d %d\\n",x/(-2),x%(-2),x/(-1024),x%(-1024));'), '-2147483648\n'),
    'signed_divisor_min': (main_code('int x=getint();printf("%d %d\\n",x/(-2147483647-1),x%(-2147483647-1));'), '-2147483648\n'),
    'signed_divisor_min_small': (main_code('int x=getint();printf("%d %d\\n",x/(-2147483647-1),x%(-2147483647-1));'), '-29\n'),
    'negative_power_divisor': (main_code('int x=getint();printf("%d %d %d %d\\n",x/(-2),x%(-2),x/(-16),x%(-16));'), '-12345\n'),
    'recursive_static': ('''int f(int n){static int s=3;s=s+1;if(n==0)return s;int saved=s;return saved+f(n-1);}
int main(){int a=f(3);int b=f(0);printf("%d %d\\n",a,b);return 0;}''', ''),
    'recursive_global_side_effect': ('''int g;void f(int n){if(n>0)f(n-1);g=g+1;return;}
int main(){f(4);printf("%d\\n",g);return 0;}''', ''),
    'recursive_void_side_effect': ('''void f(int n){if(n>0)f(n-1);printf("%d ",n);return;}
int main(){f(4);printf("\\n");return 0;}''', ''),
    'large_array_offsets': (main_code('int a[8500];int i=getint();a[i]=123;a[8499]=456;printf("%d %d\\n",a[i],a[8499]);'), '8300\n'),
    'long_printf': (main_code('int a=getint();printf("%d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d %d\\n",a+1,a+2,a+3,a+4,a+5,a+6,a+7,a+8,a+9,a+10,a+11,a+12,a+13,a+14,a+15,a+16,a+17,a+18,a+19,a+20);'), '17\n'),
    'void_with_unused_pure_call': ('''void f(int n){int a=n*2;return;}
int main(){f(3);return 0;}''', ''),
})

# Keep quotient and remainder live at once while varying divisors and register pressure.
for number, value in enumerate([-2147483648, -2147483647, -123456789, -1, 0, 1, 123456789, 2147483647]):
    divisors = [2, 3, 5, 7, 13, 31, 63, 127, 1024, 65535, 1073741823, 2147483647, -2, -3, -7, -1024]
    expressions = [f'x{operator}({divisor})' for divisor in divisors for operator in ('/', '%')]
    fmt = ' '.join(['%d'] * len(expressions)) + '\\n'
    body = 'int x=getint();printf("' + fmt + '",' + ','.join(expressions) + ');'
    VALID[f'division_matrix_{number}'] = (main_code(body), str(value)+'\n')

# Exercise all negative power-of-two divisors, including INT_MIN, at signed boundaries.
for number, value in enumerate([-2147483648, -2147483647, -1, 0, 2147483647]):
    divisors = [str(-(1 << power)) for power in range(1, 31)] + ['-2147483647-1']
    expressions = [f'x{operator}({divisor})' for divisor in divisors for operator in ('/', '%')]
    fmt = ' '.join(['%d'] * len(expressions)) + '\\n'
    body = 'int x=getint();printf("' + fmt + '",' + ','.join(expressions) + ');'
    VALID[f'negative_power_division_matrix_{number}'] = (main_code(body), str(value)+'\n')

# All eight combinations of optional for-loop header clauses.
for mask in range(8):
    init = 'i=0' if mask & 4 else ''
    cond = 'i<3' if mask & 2 else ''
    step = 'i=i+1' if mask & 1 else ''
    body = 's=s+i;'
    if not step:
        body += 'i=i+1;'
    if not cond:
        body += 'if(i==3)break;'
        if step:
            body = 'if(i==3)break;s=s+i;'
    VALID[f'for_optional_{mask}'] = (main_code(f'int i=0,s=0;for({init};{cond};{step}){{{body}}}printf("%d\\n",s);'), '')

ERRORS = {
    'a_single_amp': (main_code('if(1&0){}'), '2 a'),
    'a_single_pipe': (main_code('if(1|0){}'), '2 a'),
    'b_local': (main_code('int x;\nint x;'), '3 b'),
    'b_param': ('int f(int x,int x){return 0;}\nint main(){return 0;}','1 b'),
    'b_global': ('int x;\nint x;\nint main(){return 0;}','2 b'),
    'b_func_and_body': ('int f(){return 1;}\nint f(){\nx=1;\nreturn 2;\n}\nint main(){return 0;}','2 b\n3 c'),
    'c_variable': (main_code('x=1;'), '2 c'),
    'c_function': (main_code('f();'), '2 c'),
    'c_forward_func': ('int f(){return g();}\nint g(){return 1;}\nint main(){return 0;}','1 c'),
    'd_count': ('int f(int a){return a;}\nint main(){f();return 0;}','2 d'),
    'd_many': ('void f(){return;}\nint main(){f(1);return 0;}','2 d'),
    'e_array_to_scalar': ('void f(int x){return;}\nint main(){int a[2]; f(a);return 0;}','2 e'),
    'e_scalar_to_array': ('void f(int x[]){return;}\nint main(){int a=1; f(a);return 0;}','2 e'),
    'e_array_element': ('void f(int x[]){return;}\nint main(){int a[2]={1,2};f(a[0]);return 0;}','2 e'),
    'f_void_return': ('void f(){\nreturn 1;\n}\nint main(){return 0;}','2 f'),
    'g_missing_return': ('int f(){\nint a=1;\n}\nint main(){return 0;}','3 g'),
    'g_main': ('int main(){\nint a=1;\n}','3 g'),
    'h_const': (main_code('const int x=1;\nx=2;'), '3 h'),
    'h_const_array': (main_code('const int x[2]={1,2};\nx[0]=3;'), '3 h'),
    'h_for': (main_code('const int x=1;\nfor(x=0;;){break;}'), '3 h'),
    'h_for_step': (main_code('const int x=1;\nfor(;;x=0){break;}'), '3 h'),
    'i_decl': (main_code('int x=2'), '2 i'),
    'i_assign': (main_code('int x;\nx=2'), '3 i'),
    'j_printf': (main_code('printf("x";'), '2 j'),
    'j_call': ('int f(int x){return x;}\nint main(){\nf(2;\nreturn 0;\n}','3 j'),
    'j_func': ('int f(int x {return x;}\nint main(){return 0;}','1 j'),
    'j_if': (main_code('if(1 {;}'), '2 j'),
    'k_decl': (main_code('int a[2;'), '2 k'),
    'k_lval': (main_code('int a[2];\na[1=2;'), '3 k'),
    'k_param': ('int f(int a[){return 0;}\nint main(){return 0;}','1 k'),
    'l_printf': (main_code('printf("%d %d",1);'), '2 l'),
    'm_break': (main_code('break;'), '2 m'),
    'm_continue': (main_code('continue;'), '2 m'),
    'multiple': (main_code('int x=1;\nint x;\ny=3;\nprintf("%d");\ncontinue;'), '3 b\n4 c\n5 l\n6 m'),
}


ERRORS.update({
    'c_undefined_const_init': (main_code('const int a=missing;'), '2 c'),
    'c_undefined_const_array_size': (main_code('const int a[missing]={1};'), '2 c'),
    'c_undefined_static_array_size': (main_code('static int a[missing];'), '2 c'),
    'c_undefined_global_array_size': ('int a[missing];\nint main(){return 0;}','1 c'),
    'c_invalid_dependency': (main_code('const int n=missing;\nint a[n];'), '2 c'),
    'c_invalid_array_dependency': (main_code('const int a[missing]={1};\nint b[a[0]];'), '2 c'),
    'c_invalid_divisor_dependency': (main_code('const int n=missing;\nint a[10/n];'), '2 c'),
    'c_invalid_array_size_continued': (main_code('int a[missing];\nunknown=1;\nbreak;'), '2 c\n3 c\n4 m'),
    'c_undefined_array_size': (main_code('int a[missing];'), '2 c'),
    'c_undefined_global_const': ('const int a=missing;\nint main(){return 0;}','1 c'),
    'c_undefined_in_index': (main_code('int a[3];\na[missing]=1;'), '3 c'),
    'c_undefined_nested_arg': ('int f(int x){return x;}\nint main(){\nf(missing);\nreturn 0;\n}','3 c'),
    'c_undefined_func_with_arg': (main_code('f(1);'), '2 c'),
    'e_parenthesized_array': ('void f(int x){return;}\nint main(){int a[2];f((a));return 0;}','2 e'),
    'b_global_func': ('int a;\nint a(){return 0;}\nint main(){return 0;}','2 b'),
    'b_duplicate_const': (main_code('const int a=1;\nconst int a=2;'), '3 b'),
    'j_parenthesized_expr': (main_code('int x=(1+2;'), '2 j'),
    'i_return': ('int main(){\nreturn 0\n}','2 i'),
})


def execute(command, cwd, stdin='', timeout=10):
    try:
        p = subprocess.run([str(x) for x in command], cwd=cwd, input=stdin, text=True, capture_output=True, timeout=timeout)
        return {'code': p.returncode, 'out': p.stdout, 'err': p.stderr}
    except subprocess.TimeoutExpired:
        return {'code': -1, 'out': '', 'err': f'timeout after {timeout}s'}


def check(item, work, classes):
    name, (source, data), is_error = item
    cwd = work / name
    cwd.mkdir()
    outputs = cwd / 'outputs'; outputs.mkdir()
    (cwd / 'testfile.txt').write_text(source + '\n', encoding='utf-8')
    compiled = execute(['java', '-cp', classes, 'Compiler'], cwd)
    result = {'name':name,'source':source,'input': '' if is_error else data, 'compiler':compiled}
    error = outputs / 'error.txt'
    if is_error:
        actual = error.read_text().strip() if error.exists() else ''
        result.update(expected=data, actual=actual, passed=compiled['code']==0 and actual==data and not (outputs/'mips.txt').exists())
        return result
    reference = cwd / 'reference.c'
    reference.write_text('#include <stdio.h>\nint getint(void){int x;scanf("%d",&x);return x;}\n'+source)
    c = execute(['clang','-std=c2x','-w','-o',cwd/'reference',reference],cwd)
    if c['code'] != 0:
        result.update(passed=False,reference_error=c)
        return result
    expected=execute([cwd/'reference'],cwd,data)
    result['expected']=expected['out'].strip()
    result['reference']=expected
    if compiled['code'] != 0 or error.exists() or not (outputs/'mips.txt').exists():
        result.update(passed=False, actual=error.read_text() if error.exists() else '',stage='compiler')
        return result
    for mode,file in [('before','testfile723371504汤子煊_优化前目标代码.txt'),('after','mips.txt')]:
        result[mode]=execute(['java','-jar',MARS,'nc','me','ae2','se3','2000000',outputs/file],cwd,data)
    result['passed']=expected['code']==0 and all(result[mode]['code']==0 and result[mode]['out'].strip()==result['expected'] for mode in ('before','after'))
    return result


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--case', action='append', help='Select a named case (repeatable)')
    parser.add_argument('--report', type=pathlib.Path, help='Save detailed JSON results')
    args=parser.parse_args()
    with tempfile.TemporaryDirectory(prefix='sysy-checks-') as directory:
        work=pathlib.Path(directory); classes=work/'classes';classes.mkdir()
        subprocess.run(['javac','-encoding','UTF-8','-d',str(classes),*map(str,sorted((ROOT/'src').rglob('*.java')))],check=True)
        cases=[(name,case,False) for name,case in VALID.items()]+[(name,case,True) for name,case in ERRORS.items()]
        if args.case:
            cases=[case for case in cases if case[0] in args.case]
            if len(cases) != len(set(args.case)):
                parser.error('unknown case name')
        with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
            results=list(pool.map(lambda item:check(item,work,classes),cases))
        for result in results:
            print(('PASS' if result['passed'] else 'FAIL'),result['name'],flush=True)
            if not result['passed']:
                print(json.dumps({k:v for k,v in result.items() if k not in ('source','name','input','passed')},ensure_ascii=False),flush=True)
        print(f"{sum(r['passed'] for r in results)}/{len(results)} passed ({sum(not case[2] for case in cases)} valid and {sum(case[2] for case in cases)} error cases)")
        if args.report:
            args.report.write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
        return 0 if all(r['passed'] for r in results) else 1

if __name__=='__main__':
    raise SystemExit(main())
