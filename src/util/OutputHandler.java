package util;

import frontend.lexer.Token;
import midend.symbol.SymbolTable;
import error.Error;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@SuppressWarnings({ "CallToPrintStackTrace" })
public class OutputHandler {
    // Write the results of lexical analysis to a file.
    public static void writeLexerOutput(List<Token> tokens, String filePath) {
        StringBuilder sb = new StringBuilder();
        for (Token token : tokens) {
            sb.append(token.toString()).append("\n");
        }
        writeToFile(filePath, sb.toString());
    }

    public static void writeTraceOutput(List<String> trace, String filePath) {
        StringBuilder sb = new StringBuilder();
        for (String line : trace) {
            sb.append(line).append("\n");
        }
        writeToFile(filePath, sb.toString());
    }

    // Write the error message to the file.
    public static void writeErrorOutput(List<Error> errors, String filePath) {
        StringBuilder sb = new StringBuilder();
        for (Error error : errors) {
            sb.append(error.toString()).append("\n");
        }
        writeToFile(filePath, sb.toString());
    }

    public static void writeSymbolOutput(SymbolTable symbolTable, String filePath) {
        String content = symbolTable.toString();
        writeToFile(filePath, content);
    }

    public static void writeLlvmOutput(String llvmIrCode, String filePath) {
        writeToFile(filePath, llvmIrCode);
    }

    public static void writeMipsOutput(String mipsCode, String filePath) {
        writeToFile(filePath, mipsCode);
    }

    public static void writeLlvmBeforeOptWithName(String llvmIrCode) {
        String fileName = String.format("testfile%d%s%s_优化前中间代码.txt",
                Setting.TEST_FILE_NUMBER, Setting.STUDENT_ID, Setting.STUDENT_NAME);
        writeToFile(fileName, llvmIrCode);
    }

    public static void writeLlvmAfterOptWithName(String llvmIrCode) {
        String fileName = String.format("testfile%d%s%s_优化后中间代码.txt",
                Setting.TEST_FILE_NUMBER, Setting.STUDENT_ID, Setting.STUDENT_NAME);
        writeToFile(fileName, llvmIrCode);
    }

    public static void writeMipsBeforeOptWithName(String mipsCode) {
        String fileName = String.format("testfile%d%s%s_优化前目标代码.txt",
                Setting.TEST_FILE_NUMBER, Setting.STUDENT_ID, Setting.STUDENT_NAME);
        writeToFile(fileName, mipsCode);
    }

    public static void writeMipsAfterOptWithName(String mipsCode) {
        String fileName = String.format("testfile%d%s%s_优化后目标代码.txt",
                Setting.TEST_FILE_NUMBER, Setting.STUDENT_ID, Setting.STUDENT_NAME);
        writeToFile(fileName, mipsCode);
    }

    private static void writeToFile(String filePath, String content) {
        Path outputPath = Path.of(filePath);
        Path outputDirectory = Path.of("outputs");
        if (outputPath.getParent() == null && Files.isDirectory(outputDirectory)) {
            outputPath = outputDirectory.resolve(outputPath);
        }
        try (FileOutputStream fos = new FileOutputStream(outputPath.toFile())) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("Error writing output file: " + outputPath);
            e.printStackTrace();
        }
    }
}
