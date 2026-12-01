package com.bluelotuscoding.eidolonunchained.effigy;

import elucent.eidolon.common.block.EffigyBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** A scripted effigy: Eidolon's {@link EffigyBlock} (facing, waterlogged, an effigy tile) with a script-chosen god, look and shape. */
public class ScriptedEffigyBlock extends EffigyBlock {
    /** Every scripted effigy, for the client to register its renderers. */
    public static final List<ScriptedEffigyBlock> ALL = new CopyOnWriteArrayList<>();

    public final @Nullable ResourceLocation deity;
    public final @Nullable ResourceLocation geoModel;
    /** Played when the effigy wakes from stone. */
    public final @Nullable ResourceLocation activateSound;
    /** This block's own tile type (set when the type is registered, right after the blocks). */
    BlockEntityType<?> entityType;
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    public ScriptedEffigyBlock(EffigyBlockBuilder b) {
        super(b.createProperties());
        deity = b.deity;
        geoModel = b.geoModel;
        activateSound = b.activateSound;
        // Eidolon never sets a default: a BooleanProperty starts at true, so a hand-placed effigy would stand in water
        registerDefaultState(defaultBlockState().setValue(WATERLOGGED, false));
        // the unholy effigy's column, unless the script gave boxes (authored facing north, turned with the block)
        VoxelShape base = b.customShape.isEmpty() ? Shapes.box(0.25, 0, 0.25, 0.75, 1, 0.75) : createShape(b.customShape);
        for (var d : Direction.Plane.HORIZONTAL) shapes.put(d, rotate(base, d));
        ALL.add(this);
    }

    private static VoxelShape createShape(List<AABB> boxes) {
        return dev.latvian.mods.kubejs.block.BlockBuilder.createShape(boxes);
    }

    private static VoxelShape rotate(VoxelShape shape, Direction to) {
        if (to == Direction.NORTH) return shape;
        var boxes = new ArrayList<AABB>();
        shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> boxes.add(switch (to) {
            case SOUTH -> new AABB(1 - x2, y1, 1 - z2, 1 - x1, y2, 1 - z1);
            case WEST -> new AABB(z1, y1, 1 - x2, z2, y2, 1 - x1);
            default -> new AABB(1 - z2, y1, x1, 1 - z1, y2, x2);       // east
        }));
        return createShape(boxes);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(@NotNull Level level, @NotNull BlockState state, @NotNull BlockEntityType<T> type) {
        return level.isClientSide || type != entityType ? null : (l, p, s, tile) -> ((ScriptedEffigyTile) tile).serverTick();
    }

    public BlockEntityType<?> type() {
        return entityType;
    }

    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return new ScriptedEffigyTile(entityType, pos, state);
    }

    @Override
    @SuppressWarnings("deprecation")
    public @NotNull VoxelShape getInteractionShape(BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos) {
        return shapes.get(state.getValue(HORIZONTAL_FACING));
    }
}
