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
	
# move %5, 0
	li $t5 0
	
# move %6, 0
	li $t6 0
	
# move %7, 0
	li $t7 0
	
# move %8, 0
	li $t8 0
	
# move %9, 0
	li $t9 0
	
# move %10, 0
	li $s0 0
	
# move %11, 0
	li $s1 0
	
# move %12, 0
	li $s2 0
	
# br label %main_label0

main_label0:
	
# %13 = icmp slt i32 %12, 1000000
	li $k1 1000000
	slt $s3 $s2 $k1
	
# br i1 %13, label %main_label1, label %main_label2
	bne $s3 $zero main_label1
	j main_label2

main_label1:
	
# %14 = add i32 %11, 1
	li $k1 1
	addu $s3 $s1 $k1
	
# %15 = add i32 %10, 1
	li $k1 1
	addu $s1 $s0 $k1
	
# %16 = add i32 %9, 1
	li $k1 1
	addu $s0 $t9 $k1
	
# %17 = add i32 %8, 1
	li $k1 1
	addu $t9 $t8 $k1
	
# %18 = add i32 %7, 1
	li $k1 1
	addu $t8 $t7 $k1
	
# %19 = add i32 %6, 1
	li $k1 1
	addu $t7 $t6 $k1
	
# %20 = add i32 %5, 1
	li $k1 1
	addu $t6 $t5 $k1
	
# %21 = add i32 %4, 1
	li $k1 1
	addu $t5 $t4 $k1
	
# %22 = add i32 %3, 1
	li $k1 1
	addu $t4 $t3 $k1
	
# %23 = add i32 %2, 1
	li $k1 1
	addu $t3 $t2 $k1
	
# %24 = add i32 %1, 1
	li $k1 1
	addu $t2 $t1 $k1
	
# %25 = add i32 %0, 1
	li $k1 1
	addu $t1 $t0 $k1
	
# %26 = add i32 %12, 1
	li $k1 1
	addu $t0 $s2 $k1
	
# move %26_tmp, %26
	move $k0 $t0
	sw $k0 -4($sp)
	
# move %0, %25
	move $t0 $t1
	
# move %1, %24
	move $t1 $t2
	
# move %2, %23
	move $t2 $t3
	
# move %3, %22
	move $t3 $t4
	
# move %4, %21
	move $t4 $t5
	
# move %5, %20
	move $t5 $t6
	
# move %6, %19
	move $t6 $t7
	
# move %7, %18
	move $t7 $t8
	
# move %8, %17
	move $t8 $t9
	
# move %9, %16
	move $t9 $s0
	
# move %10, %15
	move $s0 $s1
	
# move %11, %14
	move $s1 $s3
	
# move %12, %26_tmp
	lw $s2 -4($sp)
	
# br label %main_label0
	j main_label0

main_label2:
	
# %41 = add i32 %11, %10
	addu $s2 $s1 $s0
	
# %42 = add i32 %41, %9
	addu $s0 $s2 $t9
	
# %43 = add i32 %42, %8
	addu $t9 $s0 $t8
	
# %44 = add i32 %43, %7
	addu $t8 $t9 $t7
	
# %45 = add i32 %44, %6
	addu $t7 $t8 $t6
	
# %46 = add i32 %45, %5
	addu $t6 $t7 $t5
	
# %47 = add i32 %46, %4
	addu $t5 $t6 $t4
	
# %48 = add i32 %47, %3
	addu $t4 $t5 $t3
	
# %49 = add i32 %48, %2
	addu $t3 $t4 $t2
	
# %50 = add i32 %49, %1
	addu $t2 $t3 $t1
	
# %51 = add i32 %50, %0
	addu $t1 $t2 $t0
	
# %52 = add i32 %51, 1
	li $k1 1
	addu $t0 $t1 $k1
	
# %53 = add i32 %52, 2
	li $k1 2
	addu $t1 $t0 $k1
	
# %54 = add i32 %53, 3
	li $k1 3
	addu $t0 $t1 $k1
	
# %55 = add i32 %54, 4
	li $k1 4
	addu $t1 $t0 $k1
	
# %56 = add i32 %55, 5
	li $k1 5
	addu $t0 $t1 $k1
	
# call void @putint(i32 %56)
	move $a0 $t0
	li $v0 1
	syscall
	
# ret i32 0
	li $v0 0
	jr $ra

end:
	li $v0 10
	syscall
