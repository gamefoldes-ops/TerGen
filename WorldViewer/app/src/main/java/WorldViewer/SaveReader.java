package WorldViewer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class SaveReader {
    public static final int MIN_Y = -64;
    public static final int HEIGHT = 384;

    public static List<ChunkData> readRegion(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            return readRegion(input);
        }
    }

    public static List<ChunkData> readRegion(InputStream stream) throws IOException {
        byte[] region = stream.readAllBytes();

        List<ChunkData> chunks = new ArrayList<>();
        for (int index = 0; index < 1024; index++) {
            ChunkData chunk = readChunk(region, index);
            if (chunk != null) {
                chunks.add(chunk);
            }
        }
        return chunks;
    }

    private static ChunkData readChunk(byte[] region, int index) throws IOException {
        int location = readInt(region, index * 4);
        int sectorOffset = (location >>> 8) & 0xFFFFFF;
        if (sectorOffset == 0) return null;

        long chunkPos = (long) sectorOffset * 4096;
        if (chunkPos < 8192 || chunkPos + 5 > region.length) return null;

        int length = readInt(region, (int) chunkPos);      // включает байт типа сжатия
        if (length <= 1 || chunkPos + 4 + (long) length > region.length) return null;

        int compression = region[(int) chunkPos + 4] & 0xff;
        byte[] nbt = decompress(region, (int) chunkPos + 5, length - 1, compression);

        Map<String, Object> root = new NbtParser(nbt).readRoot();
        Object level = root.get("Level");
        Map<String, Object> chunk = level instanceof Map
                ? castCompound(level)
                : root;

        // 26.4 renamed the key to lowercase "status" and uses stages that still
        // carry terrain (minecraft:initialize_light), so filtering by status text
        // drops valid chunks. Filter by content instead.
        if (!chunk.containsKey("sections")) return null;
        ChunkData data = ChunkData.fromNbt(chunk);
        return data.hasTerrain() ? data : null;
    }

    private static int readInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) << 24
                | (bytes[offset + 1] & 0xff) << 16
                | (bytes[offset + 2] & 0xff) << 8
                | bytes[offset + 3] & 0xff;
    }

    private static byte[] decompress(byte[] region, int offset, int length, int compression)
            throws IOException {
        InputStream compressed = new ByteArrayInputStream(region, offset, length);
        InputStream decoder;
        switch (compression) {
            case 1:
                decoder = new GZIPInputStream(compressed);
                break;
            case 2:
                decoder = new InflaterInputStream(compressed);
                break;
            case 3:
                decoder = compressed;
                break;
            default:
                throw new IOException("Unknown compression type: " + compression);
        }

        try (InputStream input = decoder; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            input.transferTo(output);
            return output.toByteArray();
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castCompound(Object value) {
        return (Map<String, Object>) value;
    }

    /**
     * Block name out of one palette entry. The encoding differs between saves:
     *   List&lt;String&gt;         26.4, when no block in the section has properties
     *   Map{Name, Properties}    older saves (1.18 .. 26.3)
     *   Map{id, properties}      26.4, when properties exist
     *   Map{"" -> id}            26.4, plain entry inside a List&lt;Compound&gt;
     */
    @SuppressWarnings("unchecked")
    private static String blockName(Object entry) {
        if (entry instanceof String s) return s;
        if (!(entry instanceof Map)) return null;

        Map<String, Object> m = (Map<String, Object>) entry;
        for (String key : new String[]{"Name", "id", ""}) {
            Object v = m.get(key);
            if (v instanceof String s) return s;
        }
        for (Object v : m.values()) {          // любой единственный строковый тег
            if (v instanceof String s) return s;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    public static String[][][] unpack(Map<String, Object> chunk) {
        String[][][] out = new String[16][HEIGHT][16];

        List<Object> sections = (List<Object>) chunk.get("sections");
        if (sections == null) return out;

        for (Object so : sections) {
            Map<String, Object> sec = (Map<String, Object>) so;
            int sectionY = ((Number) sec.get("Y")).byteValue();

            Map<String, Object> bs = (Map<String, Object>) sec.get("block_states");
            if (bs == null) continue;

            List<Object> palette = (List<Object>) bs.get("palette");
            if (palette == null || palette.isEmpty()) continue;
            String[] names = new String[palette.size()];
            for (int i = 0; i < palette.size(); i++) {
                names[i] = blockName(palette.get(i));
            }

            long[] data = (long[]) bs.get("data");
            int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
            int perLong = 64 / bits;

            for (int i = 0; i < 4096; i++) {
                int pIdx = 0;
                if (data != null) {
                    if (i / perLong >= data.length) continue;
                    long l = data[i / perLong];
                    int shift = (i % perLong) * bits;
                    pIdx = (int) ((l >>> shift) & ((1L << bits) - 1));
                }
                if (pIdx >= names.length) continue;

                int x = i & 15;
                int z = (i >> 4) & 15;
                int y = (i >> 8) & 15;

                int worldY = sectionY * 16 + y;
                if (worldY < MIN_Y || worldY >= MIN_Y + HEIGHT) continue;
                out[x][worldY - MIN_Y][z] = names[pIdx];
            }
        }
        return out;
    }

    private static final class NbtParser {
        private final DataInputStream in;

        NbtParser(byte[] nbt) {
            in = new DataInputStream(new ByteArrayInputStream(nbt));
        }

        Map<String, Object> readRoot() throws IOException {
            in.skipNBytes(1);                    
            int nameLength = in.readUnsignedShort();
            in.skipNBytes(nameLength);                 
            return readCompound();
        }

        Object readPayload(int type) throws IOException {
            switch (type) {
                case 1: return in.readByte();       //Byte
                case 2: return in.readShort();      //Short
                case 3: return in.readInt();        //Int
                case 4: return in.readLong();       //Long
                case 5: return in.readFloat();      //Float
                case 6: return in.readDouble();     //Double
                case 7: return ByteArray();         //ByteArray
                case 8: return readString();        //String
                case 9: return readList();          //List
                case 10: return readCompound();     //Compound
                case 11: return IntArray();         //IntArray
                case 12: return LongArray();        //LongArray
                default:
                    throw new IOException("Invalid NBT-tag: " + type);
            }
        }

        byte[] ByteArray() throws IOException {
            byte[] a = new byte[in.readInt()];
            for (int i = 0; i < a.length; i++) a[i] = in.readByte();
            return a;
        }

        String readString() throws IOException {
            byte[] a = new byte[in.readUnsignedShort()];
            in.readFully(a);
            return new String(a, StandardCharsets.UTF_8);
        }

        List<Object> readList() throws IOException {
            int elemType = in.readUnsignedByte();
            int size = in.readInt();
            List<Object> list = new ArrayList<>(size);
            for (int i = 0; i < size; i++) list.add(readPayload(elemType));
            return list;
        }

        Map<String, Object> readCompound() throws IOException {
            Map<String, Object> map = new HashMap<>();

            while (true) {
                int type = in.readUnsignedByte();
                if (type == 0) break;

                String name = readString();

                Object value = readPayload(type);
                map.put(name, value);
            }
            return map;
        }

        int[] IntArray() throws IOException {
            int[] a = new int[in.readInt()];
            for (int i = 0; i < a.length; i++) a[i] = in.readInt();
            return a;
        }

        long[] LongArray() throws IOException {
            long[] a = new long[in.readInt()];
            for (int i = 0; i < a.length; i++) a[i] = in.readLong();
            return a;
        }
    }

    public static final class ChunkData {
        public final int cx, cz;
        public final short[] height = new short[256];
        public final String[] surface = new String[256];

        private ChunkData(int cx, int cz, String[][][] blocks) {
            this.cx = cx;
            this.cz = cz;

            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int i = z * 16 + x;
                    for (int y = HEIGHT - 1; y >= 0; y--) {
                        String block = blocks[x][y][z];
                        if (block != null && !block.equals("minecraft:air")) {
                            height[i] = (short) (MIN_Y + y);
                            surface[i] = block;
                            break;
                        }
                    }
                    if (surface[i] == null) {
                        surface[i] = "minecraft:air";
                        height[i] = MIN_Y;
                    }
                }
            }
        }

        public static ChunkData fromNbt(Map<String, Object> nbt) throws IOException {
            Object x = nbt.get("xPos");
            Object z = nbt.get("zPos");
            int cx = ((Number) x).intValue();
            int cz = ((Number) z).intValue();
            return new ChunkData(cx, cz, unpack(nbt));
        }

        public String top(int lx, int lz) {
            return surface[lz * 16 + lx];
        }

        /** True when at least one column has a non-air block. */
        public boolean hasTerrain() {
            for (String s : surface) {
                if (s != null && !"minecraft:air".equals(s)) return true;
            }
            return false;
        }

        public int topY(int lx, int lz) {
            return height[lz * 16 + lx];
        }
    }
}
