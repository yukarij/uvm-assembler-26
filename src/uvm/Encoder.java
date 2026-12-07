package uvm;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.util.List;
import java.util.StringJoiner;

public final class Encoder {
    public static final int COMMAND_BYTES = 10;
    private static final int BYTE_BITS = 8;
    private static final int BYTE_MASK = 255;
    private static final int B_SHIFT = 4;
    private static final int READ_OPCODE = 4;
    private static final int LOAD_C_SHIFT = 28;
    private static final int READ_C_SHIFT = 19;
    private static final int READ_D_SHIFT = 43;
    private static final int WRITE_D_SHIFT = 52;

    private Encoder() { }

    public static byte[] instruction(Main.Instruction instruction) {
        Main.validate(instruction);
        int cShift = instruction.a() == READ_OPCODE ? READ_C_SHIFT : LOAD_C_SHIFT;
        int dShift = instruction.a() == READ_OPCODE ? READ_D_SHIFT : WRITE_D_SHIFT;
        BigInteger word = BigInteger.valueOf(instruction.a())
                .or(BigInteger.valueOf(instruction.b()).shiftLeft(B_SHIFT))
                .or(BigInteger.valueOf(instruction.c()).shiftLeft(cShift))
                .or(BigInteger.valueOf(instruction.d()).shiftLeft(dShift));
        byte[] result = new byte[COMMAND_BYTES];
        for (int index = 0; index < result.length; index++) {
            result[index] = word.shiftRight(index * BYTE_BITS).byteValue();
        }
        return result;
    }

    public static byte[] program(List<Main.Instruction> instructions) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (Main.Instruction instruction : instructions) {
            output.writeBytes(instruction(instruction));
        }
        return output.toByteArray();
    }

    public static String hex(byte[] bytes) {
        StringJoiner result = new StringJoiner(", ");
        for (byte value : bytes) {
            result.add(String.format("0x%02X", value & BYTE_MASK));
        }
        return result.toString();
    }
}
