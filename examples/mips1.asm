.data:
	_str_0: .asciiz " "

.text:

# jump to main
	jal main
	j end

main:

main_entry:

# br i1 1, label %main_label0, label %main_label2
	li $k0 1
	bne $k0 $zero main_label0
	j main_label2

main_label0:

# move %0, 5
	li $t0 5

# move %1, 6
	li $t1 6

# br label %main_label1

main_label1:

# %2 = icmp ne i32 %1, %0
	sne $t2 $t1 $t0

# br i1 %2, label %main_label3, label %main_label4
	bne $t2 $zero main_label3
	j main_label4

main_label2:

# move %0, 4
	li $t0 4

# move %1, 5
	li $t1 5

# br label %main_label1
	j main_label1

main_label3:

# %5 = add i32 %0, 1
	li $k1 1
	addu $t2 $t0 $k1

# move %4, %5

# br label %main_label5
	j main_label5

main_label4:

# move %4, %0
	move $t2 $t0

# br label %main_label5

main_label5:

# call void @putint(i32 %?)
	move $a0 $t1
	li $v0 1
	syscall

# %8 = getelementptr inbounds [2 x i8], [2 x i8]* @.str.0, i32 0, i32 0
	la $k0, _str_0
	addiu $t1 $k0 0

# call void @putstr(i8* %8)
	move $a0 $t1
	li $v0 4
	syscall

# call void @putint(i32 %?)
	move $a0 $t2
	li $v0 1
	syscall

# ret i32 0
	li $v0 0
	jr $ra

end:
	li $v0 10
	syscall
