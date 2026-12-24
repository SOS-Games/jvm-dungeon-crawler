package io.github.jvmdc.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.jvmdc.assets.AssetRoots;
import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.Tile;
import io.github.sosgames.engine.procgen.dungeon.common.TileGrid;
import io.github.sosgames.engine.procgen.dungeon.common.TileLayer;
import io.github.jvmdc.world.BlockPalette.Kind;
import org.junit.jupiter.api.Test;

import java.util.List;

class LayeredChunksTest {
    @Test
    void defaultCeilingStaysSolid() {
        TileGrid grid = new TileGrid(3, 3);
        grid.set(1, 1, Tile.ROOM_FLOOR);
        assertEquals(Kind.ROOM_FLOOR, BlockChunks.layeredKindAt(grid, 1, 1, 0));
        assertNull(BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.FLOOR));
        assertEquals(Kind.CEILING, BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.HEIGHT - 1));
    }

    @Test
    void openCeilingFlagRemovesTheLid() {
        TileGrid grid = new TileGrid(3, 3);
        grid.set(1, 1, Tile.ROOM_FLOOR);
        grid.addFlags(1, 1, TileGrid.FLAG_OPEN_CEILING);
        assertNull(BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.HEIGHT - 1));
        assertEquals(Kind.ROOM_FLOOR, BlockChunks.layeredKindAt(grid, 1, 1, 0));
    }

    @Test
    void ceilingLayerOverridesLidMaterial() {
        TileGrid grid = new TileGrid(3, 3);
        grid.set(1, 1, Tile.ROOM_FLOOR);
        grid.setLayer(TileLayer.CEILING, 1, 1, Tile.ROCK.code);
        assertEquals(Kind.ROCK, BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.HEIGHT - 1));
    }

    @Test
    void obstacleLayerFillsTheStoryBand() {
        TileGrid grid = new TileGrid(3, 3);
        grid.set(1, 1, Tile.ROOM_FLOOR);
        grid.setLayer(TileLayer.OBSTACLE, 1, 1, Tile.WALL.code);
        assertEquals(Kind.WALL, BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.FLOOR));
        assertEquals(Kind.WALL, BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.HEIGHT - 3));
        assertEquals(Kind.ROOM_FLOOR, BlockChunks.layeredKindAt(grid, 1, 1, 0));
        assertEquals(Kind.CEILING, BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.HEIGHT - 1));
    }

    @Test
    void solidTilesIgnoreLayers() {
        TileGrid grid = new TileGrid(3, 3);
        grid.set(1, 1, Tile.WALL);
        grid.addFlags(1, 1, TileGrid.FLAG_OPEN_CEILING);
        assertEquals(Kind.WALL, BlockChunks.layeredKindAt(grid, 1, 1, BlockChunks.HEIGHT - 1));
    }

    @Test
    void openCeilingMeshesWithoutALid() throws Exception {
        BlockPalette palette = BlockPalette.load(
                AssetRoots.locate().repo.resolve("game_data").resolve("block_palette.json"));
        TileGrid capped = new TileGrid(1, 1);
        capped.set(0, 0, Tile.ROOM_FLOOR);
        BlockChunks.LevelMesh withLid = BlockChunks.buildParts(dungeon(capped), palette);
        assertEquals(30, withLid.ceiling.get(0).mesh.quads);

        TileGrid open = new TileGrid(1, 1);
        open.set(0, 0, Tile.ROOM_FLOOR);
        open.addFlags(0, 0, TileGrid.FLAG_OPEN_CEILING);
        BlockChunks.LevelMesh withoutLid = BlockChunks.buildParts(dungeon(open), palette);
        assertEquals(0, withoutLid.ceiling.get(0).mesh.quads);
        assertEquals(30, withoutLid.shell.get(0).mesh.quads);
    }

    private static Dungeon dungeon(TileGrid grid) {
        return new Dungeon(0, LayoutConfig.attached(), grid, List.of(), List.of(), null, -1, -1);
    }
}
