package org.ratta.minecraftCookieAbility.ability.abilities;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Bukkit 객체와 분리된 지형 저장 파일. 파일 작업은 비동기 스케줄러에서 호출한다. */
final class BuilderTerrainStorage {
    static final int SLOTS = 45;
    static final int NAME_MAX = 32;
    private static final int MAGIC = 0x4254524E; // BTRN
    private static final int VERSION = 1;

    record Size(int x, int y, int z) {}
    record Position(int x, int y, int z) {}
    record Cell(Position pos, String data) {}
    record Header(String name, Instant created, Size size, int count) {}
    record Terrain(Header header, List<Cell> cells) {}

    private final Path folder;

    BuilderTerrainStorage(Path pluginFolder) {
        folder = pluginFolder.resolve("builder_terrain");
    }

    Header header(UUID owner, int slot) throws IOException {
        try (DataInputStream in = input(owner, slot)) {
            return readHeader(in);
        } catch (NoSuchFileException ignored) {
            return null;
        }
    }

    Terrain load(UUID owner, int slot) throws IOException {
        try (DataInputStream in = input(owner, slot)) {
            Header header = readHeader(in);
            List<Cell> cells = new ArrayList<>();
            Set<Position> positions = new HashSet<>();
            Size size = header.size();
            for (int i = 0; i < header.count(); i++) {
                Position pos = new Position(in.readInt(), in.readInt(), in.readInt());
                if (pos.x() < 0 || pos.x() >= size.x() || pos.y() < 0 || pos.y() >= size.y()
                        || pos.z() < 0 || pos.z() >= size.z() || !positions.add(pos)) {
                    throw new IOException("잘못된 지형 블록 좌표");
                }
                cells.add(new Cell(pos, in.readUTF()));
            }
            if (in.read() != -1) throw new IOException("잘못된 지형 파일 길이");
            return new Terrain(header, List.copyOf(cells));
        }
    }

    void save(UUID owner, int slot, Terrain terrain) throws IOException {
        Path target = file(owner, slot);
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), "terrain-", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp)))) {
                Header h = terrain.header();
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeUTF(h.name());
                out.writeLong(h.created().toEpochMilli());
                out.writeInt(h.size().x());
                out.writeInt(h.size().y());
                out.writeInt(h.size().z());
                out.writeInt(h.count());
                for (Cell cell : terrain.cells()) {
                    out.writeInt(cell.pos().x());
                    out.writeInt(cell.pos().y());
                    out.writeInt(cell.pos().z());
                    out.writeUTF(cell.data());
                }
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private DataInputStream input(UUID owner, int slot) throws IOException {
        return new DataInputStream(new BufferedInputStream(Files.newInputStream(file(owner, slot))));
    }

    private Path file(UUID owner, int slot) {
        return folder.resolve(owner.toString()).resolve((slot + 1) + ".dat");
    }

    private static Header readHeader(DataInputStream in) throws IOException {
        if (in.readInt() != MAGIC || in.readInt() != VERSION) throw new IOException("지원하지 않는 지형 파일 형식");
        String name = in.readUTF();
        Instant created = Instant.ofEpochMilli(in.readLong());
        Size size = new Size(in.readInt(), in.readInt(), in.readInt());
        int count = in.readInt();
        // 첫 두 축의 곱은 int 두 개의 곱까지 안전하다. 세 번째 축은 곱하지 않고 비교한다.
        long area = (long) size.x() * size.y();
        if (name.isBlank() || name.codePointCount(0, name.length()) > NAME_MAX
                || size.x() < 1 || size.y() < 1 || size.z() < 1 || count < 1
                || (count - 1L) / size.z() >= area) {
            throw new IOException("잘못된 지형 저장 정보");
        }
        return new Header(name, created, size, count);
    }
}
