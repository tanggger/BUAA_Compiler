package midend.llvm.constant;

import backend.mips.assembly.data.MipsAsciiz;
import midend.llvm.type.IrArrayType;
import midend.llvm.type.IrBaseType;
import midend.llvm.type.IrPointerType;

public class IrConstantString extends IrConstant {
    private final String value;

    public IrConstantString(String name, String value) {
        super(new IrPointerType(new IrArrayType(getStringLength(value), IrBaseType.INT8)), name);
        this.value = value;
    }

    public String getValue() {
        return value;
    }

    private static int getStringLength(String string) {
        int length = 0;
        for (int i = 0; i < string.length(); i++) {
            if (string.charAt(i) != '\\') {
                length++;
            } else {
                if (i != string.length() - 1 && string.charAt(i + 1) == 'n') {
                    i++;
                    length++;
                }
            }
        }
        return length + 1;
    }

    @Override
    public boolean isZero() {
        return false;
    }

    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        builder.append(name);
        builder.append(" = private unnamed_addr constant ");
        builder.append(((IrPointerType) type).getTargetType().toString());
        builder.append(" c\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\n') {
                builder.append("\\0A");
            } else if (c == '\t') {
                builder.append("\\09");
            } else if (c == '\0') {
                continue;
            } else if (c == '\\') {
                builder.append("\\\\");
            } else if (c == '"') {
                builder.append("\\22");
            } else if (c >= 32 && c <= 126) {
                builder.append(c);
            } else {
                builder.append(String.format("\\%02X", (int) c));
            }
        }
        builder.append("\\00\"");
        return builder.toString();
    }

    public void toMips() {
        String label = getName().replace(".", "_").replace("@", "");
        String content = value;
        new MipsAsciiz(label, content);
    }
}
