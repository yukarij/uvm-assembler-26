package uvm;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

public final class AssemblerTests {
    private static int checks;

    private AssemblerTests() { }

    public static void main(String[] arguments) throws Exception {
        specification();
        boundaries();
        badPrograms();
        commandLine();
        System.out.println("PASS: " + checks + " checks");
    }

    private static void specification() throws Exception {
        List<Main.Instruction> program = Main.parse(Files.readString(Path.of("examples/spec.csv")));
        String[] expected = {"e0270070100000000000", "c435f00e008015000000",
            "623900800a0000070000", "08130090090000000000"};
        equal(4, program.size());
        for (int index = 0; index < expected.length; index++) {
            byte[] binary = Encoder.instruction(program.get(index));
            check(Arrays.equals(binary, HexFormat.of().parseHex(expected[index])));
            equal(10, binary.length);
        }
        equal(40, Encoder.program(program).length);
        check(program.get(0).fields().equals("A=0, B=638, C=263"));
        check(program.get(1).fields().equals("A=4, B=860, C=478, D=688"));
        check(program.get(2).fields().equals("A=2, B=918, C=168, D=112"));
        check(program.get(3).fields().equals("A=8, B=304, C=153"));
    }

    private static void boundaries() {
        String text = "LOAD,16777215,1023\nREAD,32767,16777215,16777215\n"
                + "WRITE,16777215,16777215,32767\nNOT,16777215,16777215";
        byte[] binary = Encoder.program(Main.parse(text));
        equal(40, binary.length);
        check(Arrays.equals(Encoder.instruction(Main.parse("LOAD,0,0").get(0)), new byte[10]));
        String[] parts = {"READ,0,0,8388608", "WRITE,0,0,32767"};
        for (String part : parts) {
            byte[] bytes = Encoder.instruction(Main.parse(part).get(0));
            check(bytes[8] != 0);
        }
        equal(4, Main.parse("\n LOAD , 1 , 2 \n\nREAD,0,1,2\nWRITE,1,2,0\nNOT,1,2\n").size());
    }

    private static void badPrograms() {
        String[] bad = {"", " \n", "BAD,1,2", "load,1,2", "LOAD,1", "LOAD,1,2,3",
            "READ,1,2", "WRITE,1,2,3,4", "NOT,1,2,3", "LOAD,-1,1", "LOAD,1,-1",
            "LOAD,1,1024", "LOAD,16777216,1", "READ,32768,0,0", "READ,0,16777216,0",
            "READ,0,0,16777216", "WRITE,0,0,32768", "NOT,0,16777216",
            "LOAD,,1", "LOAD,1,", "LOAD,1.0,2", "LOAD,0x10,2", "LOAD,1,2,",
            "LOAD,999999999999999999999999,1", "LOAD,1,2\nNOT,1,invalid"};
        for (String text : bad) {
            fails(() -> Main.parse(text));
        }
        fails(() -> Encoder.instruction(new Main.Instruction(15, 0, 0, 0)));
        fails(() -> Encoder.instruction(new Main.Instruction(0, 0, 0, 1)));
        try {
            Main.parse("LOAD,1,2\nNOT,1,invalid");
            throw new AssertionError("Expected line diagnostic");
        } catch (IllegalArgumentException exception) {
            check(exception.getMessage().contains("Line 2:"));
        }
    }

    private static void commandLine() throws Exception {
        Path output = Path.of("build", "test-result.bin");
        ProcessResult result = process("--source", "examples/spec.csv", "--output", output.toString(), "--test");
        equal(0, result.status());
        equal(40, Files.size(output));
        check(result.text().contains("Size: 40 bytes"));
        check(result.text().contains("0xE0, 0x27, 0x00, 0x70"));
        ProcessResult ir = process("--source", "examples/spec.csv", "--output", "build/ir-unused.bin",
                "--test", "--ir");
        equal(0, ir.status());
        check(ir.text().contains("A=0, B=638, C=263"));
        check(!ir.text().contains("0x"));
        String[][] bad = {{}, {"--source"}, {"--source", "missing", "--output", "build/a.bin"},
            {"--unknown", "x"}, {"--test", "--test"}, {"--source", "examples/spec.csv", "--output"},
            {"--source", "examples/spec.csv", "--output", "examples/spec.csv"}};
        for (String[] arguments : bad) {
            equal(1, process(arguments).status());
        }
        equal(0, process("--self-test").status());
        equal(0, process("--help").status());
    }

    private record ProcessResult(int status, String text) { }

    private static ProcessResult process(String... arguments) throws Exception {
        String executable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        java.util.ArrayList<String> command = new java.util.ArrayList<>(
                List.of(executable, "-cp", "build", "uvm.Main"));
        command.addAll(List.of(arguments));
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        return new ProcessResult(process.waitFor(), output);
    }

    private static void fails(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException exception) {
            checks++;
            return;
        }
        throw new AssertionError("Expected invalid input");
    }

    private static void equal(long expected, long actual) {
        check(expected == actual);
    }

    private static void check(boolean condition) {
        checks++;
        if (!condition) {
            throw new AssertionError("Check failed: " + checks);
        }
    }
}
