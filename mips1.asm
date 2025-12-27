.data:
	_str_0: .asciiz "sum="
	_str_1: .asciiz " flag="
	_str_2: .asciiz " i="
	_str_3: .asciiz " j="
	_str_4: .asciiz " k="
	_str_5: .asciiz "\n"

.text:
	
# jump to main
	jal main
	j end

main:

main_entry:
	
# move %0, 0
	li $t0 0
	
# move %1, 0
	li $t1 0
	
# move %2, 0
	li $t2 0
	
# move %3, 0
	li $t3 0
	
# move %4, 0
	li $t4 0
	
# br label %main_label0

main_label0:
	
# %5 = icmp slt i32 %4, 5
	slti $t5 $t4 5
	
# br i1 %5, label %main_label1, label %main_label3
	bne $t5 $zero main_label1
	j main_label3

main_label1:
	
# %6 = icmp eq i32 %4, 0
	seq $t5 $t4 0
	
# br i1 %6, label %main_label5, label %main_label6
	bne $t5 $zero main_label5
	j main_label6

main_label2:
	
# %7 = add i32 %4, 1
	li $k1 1
	addu $t9 $t4 $k1
	
# move %0, %7
	move $t0 $t5
	
# move %1, %8
	move $t1 $t6
	
# move %2, %9
	move $t2 $t7
	
# move %3, %10
	move $t3 $t8
	
# move %4, %7
	move $t4 $t9
	
# br label %main_label0
	j main_label0

main_label3:
	
# move %12, %0
	move $t5 $t0
	
# move %13, %1
	move $t6 $t1
	
# move %14, %2
	move $t7 $t2
	
# move %15, %3
	move $t8 $t3
	
# br label %main_label4

main_label4:
	
# %17 = getelementptr inbounds [5 x i8], [5 x i8]* @.str.0, i32 0, i32 0
	la $k0, _str_0
	addiu $t9 $k0 0
	
# call void @putstr(i8* %17)
	move $a0 $t9
	li $v0 4
	syscall
	
# call void @putint(i32 %?)
	move $a0 $t6
	li $v0 1
	syscall
	
# %18 = getelementptr inbounds [7 x i8], [7 x i8]* @.str.1, i32 0, i32 0
	la $k0, _str_1
	addiu $t6 $k0 0
	
# call void @putstr(i8* %18)
	move $a0 $t6
	li $v0 4
	syscall
	
# call void @putint(i32 %?)
	move $a0 $t5
	li $v0 1
	syscall
	
# %19 = getelementptr inbounds [4 x i8], [4 x i8]* @.str.2, i32 0, i32 0
	la $k0, _str_2
	addiu $t5 $k0 0
	
# call void @putstr(i8* %19)
	move $a0 $t5
	li $v0 4
	syscall
	
# call void @putint(i32 %?)
	move $a0 $t4
	li $v0 1
	syscall
	
# %20 = getelementptr inbounds [4 x i8], [4 x i8]* @.str.3, i32 0, i32 0
	la $k0, _str_3
	addiu $t4 $k0 0
	
# call void @putstr(i8* %20)
	move $a0 $t4
	li $v0 4
	syscall
	
# call void @putint(i32 %?)
	move $a0 $t8
	li $v0 1
	syscall
	
# %21 = getelementptr inbounds [4 x i8], [4 x i8]* @.str.4, i32 0, i32 0
	la $k0, _str_4
	addiu $t4 $k0 0
	
# call void @putstr(i8* %21)
	move $a0 $t4
	li $v0 4
	syscall
	
# call void @putint(i32 %?)
	move $a0 $t7
	li $v0 1
	syscall
	
# %22 = getelementptr inbounds [2 x i8], [2 x i8]* @.str.5, i32 0, i32 0
	la $k0, _str_5
	addiu $t4 $k0 0
	
# call void @putstr(i8* %22)
	move $a0 $t4
	li $v0 4
	syscall
	
# ret i32 0
	li $v0 0
	jr $ra

main_label5:
	
# move %7, %0
	move $t5 $t0
	
# move %8, %1
	move $t6 $t1
	
# move %9, %2
	move $t7 $t2
	
# move %10, %3
	move $t8 $t3
	
# br label %main_label2
	j main_label2

main_label6:
	
# %27 = mul i32 %4, 100
	li $k1 100
	mult $t4 $k1
	mflo $t5
	
# move %23, %0
	move $t6 $t0
	
# move %24, %1
	move $t7 $t1
	
# move %25, %2
	move $t8 $t2
	
# move %26, 0
	li $t9 0
	
# br label %main_label7

main_label7:
	
# %32 = icmp slt i32 %26, 5
	slti $s0 $t9 5
	
# br i1 %32, label %main_label8, label %main_label10
	bne $s0 $zero main_label8
	j main_label10

main_label8:
	
# %33 = icmp eq i32 %26, 0
	seq $s0 $t9 0
	
# br i1 %33, label %main_label12, label %main_label13
	bne $s0 $zero main_label12
	j main_label13

main_label9:
	
# %34 = add i32 %26, 1
	li $k1 1
	addu $s3 $t9 $k1
	
# move %23, %29
	move $t6 $s0
	
# move %24, %30
	move $t7 $s1
	
# move %25, %31
	move $t8 $s2
	
# move %26, %34
	move $t9 $s3
	
# br label %main_label7
	j main_label7

main_label10:
	
# move %33, %23
	move $t5 $t6
	
# move %34, %24
	move $s0 $t7
	
# move %35, %25
	move $s1 $t8
	
# br label %main_label11

main_label11:
	
# %42 = icmp ne i32 %33, 0
	sne $s2 $t5 0
	
# br i1 %42, label %main_label27, label %main_label28
	bne $s2 $zero main_label27
	j main_label28

main_label12:
	
# move %29, %23
	move $s0 $t6
	
# move %30, %24
	move $s1 $t7
	
# move %31, %25
	move $s2 $t8
	
# br label %main_label9
	j main_label9

main_label13:
	
# %46 = icmp eq i32 %26, 4
	seq $s0 $t9 4
	
# br i1 %46, label %main_label14, label %main_label15
	bne $s0 $zero main_label14
	j main_label15

main_label14:
	
# move %33, %23
	move $t5 $t6
	
# move %34, %24
	move $s0 $t7
	
# move %35, %25
	move $s1 $t8
	
# br label %main_label11
	j main_label11

main_label15:
	
# %50 = mul i32 %26, 10
	li $k1 10
	mult $t9 $k1
	mflo $s0
	
# move %39, %24
	move $s1 $t7
	
# move %40, 0
	li $s2 0
	
# br label %main_label16

main_label16:
	
# %53 = icmp slt i32 %40, 5
	slti $s3 $s2 5
	
# br i1 %53, label %main_label17, label %main_label19
	bne $s3 $zero main_label17
	j main_label19

main_label17:
	
# %54 = srem i32 %40, 2
	sra $k0 $s2 31
	srl $k0 $k0 31
	addu $k0 $s2 $k0
	sra $k1 $k0 1
	sll $k1 $k1 1
	subu $s3 $s2 $k1
	
# %55 = icmp eq i32 %54, 0
	seq $s4 $s3 0
	
# br i1 %55, label %main_label21, label %main_label22
	bne $s4 $zero main_label21
	j main_label22

main_label18:
	
# %56 = add i32 %40, 1
	li $k1 1
	addu $s4 $s2 $k1
	
# move %39, %44
	move $s1 $s3
	
# move %40, %56
	move $s2 $s4
	
# br label %main_label16
	j main_label16

main_label19:
	
# move %46, %23
	move $s0 $t6
	
# move %47, %39
	move $s3 $s1
	
# br label %main_label20

main_label20:
	
# %61 = icmp ne i32 %46, 0
	sne $s4 $s0 0
	
# br i1 %61, label %main_label25, label %main_label26
	bne $s4 $zero main_label25
	j main_label26

main_label21:
	
# move %44, %39
	move $s3 $s1
	
# br label %main_label18
	j main_label18

main_label22:
	
# %63 = add i32 %39, %27
	addu $s3 $s1 $t5
	
# %64 = add i32 %63, %50
	addu $s4 $s3 $s0
	
# %65 = add i32 %64, %40
	addu $s3 $s4 $s2
	
# %66 = icmp sgt i32 %65, 1000
	sgt $s4 $s3 1000
	
# br i1 %66, label %main_label23, label %main_label24
	bne $s4 $zero main_label23
	j main_label24

main_label23:
	
# move %46, 1
	li $s0 1
	
# move %47, %65
	
# br label %main_label20
	j main_label20

main_label24:
	
# move %44, %65
	
# br label %main_label18
	j main_label18

main_label25:
	
# move %33, %46
	move $t5 $s0
	
# move %34, %47
	move $s0 $s3
	
# move %35, %40
	move $s1 $s2
	
# br label %main_label11
	j main_label11

main_label26:
	
# move %29, %46
	
# move %30, %47
	move $s1 $s3
	
# move %31, %40
	
# br label %main_label9
	j main_label9

main_label27:
	
# move %12, %33
	
# move %13, %34
	move $t6 $s0
	
# move %14, %35
	move $t7 $s1
	
# move %15, %26
	move $t8 $t9
	
# br label %main_label4
	j main_label4

main_label28:
	
# move %7, %33
	
# move %8, %34
	move $t6 $s0
	
# move %9, %35
	move $t7 $s1
	
# move %10, %26
	move $t8 $t9
	
# br label %main_label2
	j main_label2

end:
	li $v0 10
	syscall
