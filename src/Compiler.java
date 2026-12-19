import backend.PeepHole;
import backend.mips.MipsBuilder;
import backend.mips.MipsModule;
import error.ErrorRecorder;
import error.Error;
import frontend.lexer.Lexer;
import frontend.parser.Parser;
import frontend.ast.CompUnit;
import midend.SemanticAnalyzer;
import midend.llvm.IrModule;
import midend.llvm.value.IrFunction;
import midend.symbol.SymbolTable;
import midend.visit.Visitor;
import optimize.OptimizeManager;
import util.FileHandler;
import util.OutputHandler;
import util.Setting;
import util.HandleComplexity;

import java.util.List;

@SuppressWarnings("SpellCheckingInspection")
public class Compiler {
    public static void main(String[] args) {
        String inputFile = "testfile.txt";
        String lexerFile = "lexer.txt";
        String parserFile = "parser.txt";
        String symbolFile = "symbol.txt";
        String llvmFile = "llvm_ir.txt";
        String llvmInitFile = "llvm_ir_init.txt";
        String mipsFile = "mips.txt";
        String errorOutputFile = "error.txt";

        // Read the source file.
        String sourceCode = FileHandler.readFile(inputFile);
        if (sourceCode == null) {
            return;
        }

        ErrorRecorder recorder = new ErrorRecorder();

        // Lexical analysis.
        Lexer lexer = new Lexer(sourceCode, recorder);
        lexer.analyze();

        Parser parser = new Parser(lexer.getTokens(), recorder);
        SymbolTable.initGlobalTable(recorder);
        CompUnit astRoot = parser.parse();

        SemanticAnalyzer analyzer = new SemanticAnalyzer();
        analyzer.analyze(astRoot);

        // 语义分析后立即检查错误，如有错误则输出并退出，不执行代码生成
        if (recorder.hasErrors()) {
            List<Error> errors = recorder.getErrors();
            OutputHandler.writeErrorOutput(errors, errorOutputFile);
        } else {
            Visitor visitorBeforeOpt = new Visitor(astRoot);
            IrModule llvmModuleBeforeOpt = visitorBeforeOpt.generate();
            String llvmIrCodeBeforeOpt = llvmModuleBeforeOpt.toString();
            MipsModule mipsModuleBeforeOpt = new MipsModule();
            MipsBuilder.setMipsModule(mipsModuleBeforeOpt);
            llvmModuleBeforeOpt.toMips();
            String mipsCodeBeforeOpt = mipsModuleBeforeOpt.toString();

            SymbolTable.resetTraversal();

            Visitor visitorAfterOpt = new Visitor(astRoot);
            IrModule llvmModuleAfterOpt = visitorAfterOpt.generate();
            if (Setting.FINE_TUNING) {
                for (IrFunction function : llvmModuleAfterOpt.getFunctionList()) {
                    if (!function.isBuiltIn()) {
                        function.buildNameMap();
                    }
                }
                OptimizeManager.init(llvmModuleAfterOpt);
                OptimizeManager.optimize();
                for (IrFunction function : llvmModuleAfterOpt.getFunctionList()) {
                    if (!function.isBuiltIn()) {
                        function.buildNameMap();
                    }
                }
            }
            String llvmIrCodeAfterOpt = llvmModuleAfterOpt.toString();
            if (Setting.FINE_TUNING) {
                new optimize.RemovePhi().Optimize();
                new optimize.ActiveAnalysis().Optimize();
            }
            MipsModule mipsModuleAfterOpt = new MipsModule();
            MipsBuilder.setMipsModule(mipsModuleAfterOpt, Setting.FINE_TUNING);
            llvmModuleAfterOpt.toMips();
            if (Setting.FINE_TUNING) {
                PeepHole peepHole = new PeepHole(mipsModuleAfterOpt);
                peepHole.peep();
            }
            String mipsCodeAfterOpt = mipsModuleAfterOpt.toString();

            // 代码到达此处说明无错误，直接输出结果
            OutputHandler.writeLexerOutput(lexer.getTokens(), lexerFile);
            OutputHandler.writeTraceOutput(parser.getOutput(), parserFile);
            OutputHandler.writeSymbolOutput(SymbolTable.getCurrentSymbolTable(), symbolFile);

            OutputHandler.writeLlvmOutput(llvmIrCodeBeforeOpt, llvmInitFile);
            OutputHandler.writeLlvmOutput(llvmIrCodeAfterOpt, llvmFile);
            OutputHandler.writeMipsOutput(mipsCodeAfterOpt, mipsFile);

            OutputHandler.writeLlvmBeforeOptWithName(llvmIrCodeBeforeOpt);
            OutputHandler.writeLlvmAfterOptWithName(llvmIrCodeAfterOpt);
            OutputHandler.writeMipsBeforeOptWithName(mipsCodeBeforeOpt);
            OutputHandler.writeMipsAfterOptWithName(mipsCodeAfterOpt);

            HandleComplexity.PrintReport(mipsModuleAfterOpt);
        }

    }
}
