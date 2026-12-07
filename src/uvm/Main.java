package uvm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Set;

public final class Main {
    private static final int LOAD = 0;
    private static final int READ = 4;
    private static final int WRITE = 2;
    private static final int NOT = 8;
    private static final int ADDRESS_BITS = 24;
    private static final int OFFSET_BITS = 15;
    private static final int CONSTANT_BITS = 10;
    private static final int MAX_FIELDS = 4;
    private static final Map<String, Integer> OPCODES = Map.of(
            "LOAD", LOAD, "READ", READ, "WRITE", WRITE, "NOT", NOT);

    private Main() { }

    public record Instruction(int a, long b, long c, long d) {
        public String fields() {
            String text = "A=" + a + ", B=" + b + ", C=" + c;
            return a == READ || a == WRITE ? text + ", D=" + d : text;
        }
    }

    private record Options(Path source, Path output, boolean test, boolean ir) { }

    public static void main(String[] arguments) {
        try {
            if (arguments.length == 1 && arguments[0].equals("--self-test")) {
                selfTest();
                return;
            }
            if (arguments.length == 1 && arguments[0].equals("--help")) {
                System.out.println("Usage: --source FILE.csv --output FILE.bin [--test] [--ir]");
                return;
            }
            assemble(options(arguments));
        } catch (IllegalArgumentException | IOException exception) {
            System.err.println("Error: " + exception.getMessage());
            System.exit(1);
        }
    }

    private static Options options(String[] arguments) {
        Map<String, String> paths = new LinkedHashMap<>();
        Set<String> flags = new HashSet<>();
        for (int index = 0; index < arguments.length; index++) {
            String argument = arguments[index];
            if (argument.equals("--test") || argument.equals("--ir")) {
                if (!flags.add(argument)) {
                    throw new IllegalArgumentException("Repeated option: " + argument);
                }
            } else {
                addPath(paths, argument, next(arguments, ++index));
            }
        }
        if (!paths.containsKey("--source") || !paths.containsKey("--output")) {
            throw new IllegalArgumentException("Both --source and --output are required");
        }
        return new Options(Path.of(paths.get("--source")), Path.of(paths.get("--output")),
                flags.contains("--test"), flags.contains("--ir"));
    }

    private static void addPath(Map<String, String> paths, String name, String value) {
        if (!name.equals("--source") && !name.equals("--output")) {
            throw new IllegalArgumentException("Unknown option: " + name);
        }
        if (paths.putIfAbsent(name, value) != null) {
            throw new IllegalArgumentException("Repeated option: " + name);
        }
    }

    private static String next(String[] arguments, int index) {
        if (index >= arguments.length || arguments[index].startsWith("--")) {
            throw new IllegalArgumentException("Missing option value");
        }
        return arguments[index];
    }

    private static void assemble(Options options) throws IOException {
        List<Instruction> program = parse(Files.readString(options.source(), StandardCharsets.UTF_8));
        if (options.ir()) {
            if (options.test()) {
                program.forEach(instruction -> System.out.println(instruction.fields()));
            }
            return;
        }
        byte[] binary = Encoder.program(program);
        if (options.source().toAbsolutePath().normalize().equals(options.output().toAbsolutePath().normalize())
                || Files.exists(options.output()) && Files.isSameFile(options.source(), options.output())) {
            throw new IllegalArgumentException("Source and output must be different files");
        }
        Path parent = options.output().toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Files.write(options.output(), binary);
        System.out.println("Size: " + Files.size(options.output()) + " bytes");
        if (options.test()) {
            for (Instruction instruction : program) {
                System.out.println(Encoder.hex(Encoder.instruction(instruction)));
            }
        }
    }

    public static List<Instruction> parse(String text) {
        List<Instruction> result = new ArrayList<>();
        String[] lines = text.split("\\R", -1);
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].trim();
            if (!line.isEmpty()) {
                try {
                    result.add(parseLine(line));
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException("Line " + (index + 1) + ": " + exception.getMessage());
                }
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("Program contains no instructions");
        }
        return List.copyOf(result);
    }

    private static Instruction parseLine(String line) {
        String[] fields = line.split(",", -1);
        Integer opcode = OPCODES.get(fields[0].trim());
        if (opcode == null) {
            throw new IllegalArgumentException("Unknown command: " + fields[0]);
        }
        int expected = opcode == READ || opcode == WRITE ? MAX_FIELDS : MAX_FIELDS - 1;
        if (fields.length != expected) {
            throw new IllegalArgumentException("Expected " + expected + " CSV fields");
        }
        long b = number(fields[1]);
        long c = number(fields[2]);
        long d = fields.length == MAX_FIELDS ? number(fields[MAX_FIELDS - 1]) : 0;
        Instruction instruction = new Instruction(opcode, b, c, d);
        validate(instruction);
        return instruction;
    }

    private static long number(String text) {
        if (!text.trim().matches("[0-9]+")) {
            throw new IllegalArgumentException("Expected an unsigned decimal integer: " + text);
        }
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Integer is too large: " + text);
        }
    }

    public static void validate(Instruction instruction) {
        if (!OPCODES.containsValue(instruction.a())) {
            throw new IllegalArgumentException("Unknown opcode: " + instruction.a());
        }
        int bBits = instruction.a() == READ ? OFFSET_BITS : ADDRESS_BITS;
        int cBits = instruction.a() == LOAD ? CONSTANT_BITS : ADDRESS_BITS;
        range(instruction.b(), bBits, "B");
        range(instruction.c(), cBits, "C");
        int dBits = instruction.a() == READ ? ADDRESS_BITS : OFFSET_BITS;
        range(instruction.d(), dBits, "D");
        if ((instruction.a() == LOAD || instruction.a() == NOT) && instruction.d() != 0) {
            throw new IllegalArgumentException("Command does not have field D");
        }
    }

    private static void range(long value, int bits, String name) {
        if (value < 0 || value >= (1L << bits)) {
            throw new IllegalArgumentException("Field " + name + " must fit " + bits + " bits");
        }
    }

    private static void selfTest() {
        List<Instruction> program = parse("LOAD,638,263\nREAD,860,478,688\nWRITE,918,168,112\nNOT,304,153");
        List<Instruction> expected = List.of(new Instruction(0, 638, 263, 0),
                new Instruction(4, 860, 478, 688), new Instruction(2, 918, 168, 112),
                new Instruction(8, 304, 153, 0));
        if (!program.equals(expected)) {
            throw new AssertionError("Specification fields do not match");
        }
        program.forEach(instruction -> System.out.println(instruction.fields()));
        System.out.println("PASS: four specification field sequences");
    }
}
