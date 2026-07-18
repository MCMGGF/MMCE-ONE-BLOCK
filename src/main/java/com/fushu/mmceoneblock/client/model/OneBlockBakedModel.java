package com.fushu.mmceoneblock.client.model;

import com.fushu.mmceguiext.api.client.model.RetexturedModelCache;
import com.fushu.mmceoneblock.common.block.BlockSingleBlockMachineController;
import com.fushu.mmceoneblock.common.config.MachineBlockDefinition;
import com.fushu.mmceoneblock.common.config.MachineDefinition;
import com.fushu.mmceoneblock.common.item.ItemBlockSingleBlockMachineController;
import com.fushu.mmceoneblock.common.model.OneBlockModelState;
import com.fushu.mmceoneblock.common.model.OneBlockRenderState;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemOverrideList;
import net.minecraft.client.renderer.block.model.ModelRotation;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.common.property.IExtendedBlockState;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class OneBlockBakedModel extends BakedModelWrapper<IBakedModel> {
    private final RetexturedModelCache modelCache = new RetexturedModelCache();
    private final ItemOverrideList overrides = new OneBlockItemOverrides();

    public OneBlockBakedModel(IBakedModel originalModel) {
        super(originalModel);
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable IBlockState state, @Nullable EnumFacing side, long rand) {
        if (state != null && state.getBlock() instanceof BlockSingleBlockMachineController) {
            BlockSingleBlockMachineController block = (BlockSingleBlockMachineController) state.getBlock();
            IBakedModel resolved = resolveBlockModel(block.getDefinition(), extractRenderState(state), facing(state));
            if (resolved != null) {
                return resolved.getQuads(state, side, rand);
            }
        }
        return super.getQuads(state, side, rand);
    }

    @Override
    public ItemOverrideList getOverrides() {
        return overrides;
    }

    @Nullable
    private IBakedModel resolveBlockModel(MachineDefinition definition,
                                          @Nullable OneBlockRenderState renderState,
                                          EnumFacing facing) {
        if (definition == null) {
            return null;
        }
        MachineBlockDefinition block = definition.getBlock();
        MachineBlockDefinition.RenderState state = resolveState(renderState);
        MachineBlockDefinition.ModelVariant variant = block.getStateVariant(state);
        String source = variant != null && variant.getModel() != null ? variant.getModel() : block.getModel();
        Map<String, String> textures = new LinkedHashMap<String, String>(block.getTextures());
        if (variant != null) {
            textures.putAll(variant.getTextures());
        }

        MachineBlockDefinition.TextureLevel level = selectTextureLevel(block, renderState);
        if (level != null) {
            if (level.getModel() != null) {
                source = level.getModel();
            }
            textures.putAll(level.getTextures());
        }
        return bake(source, textures, facing);
    }

    @Nullable
    private IBakedModel resolveItemModel(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemBlockSingleBlockMachineController)) {
            return null;
        }
        ItemBlockSingleBlockMachineController item = (ItemBlockSingleBlockMachineController) stack.getItem();
        MachineDefinition definition = item.getBlock().getDefinition();
        if (definition == null) {
            return null;
        }
        MachineBlockDefinition block = definition.getBlock();
        String source = block.getItemModel() == null ? block.getModel() : block.getItemModel();
        return bake(source, block.getTextures(), EnumFacing.NORTH);
    }

    @Nullable
    private IBakedModel bake(@Nullable String source,
                             Map<String, String> textures,
                             EnumFacing facing) {
        ResourceLocation sourceModel = toModelLocation(source);
        if (sourceModel == null) {
            return null;
        }
        return modelCache.resolve(sourceModel, toTextureLocations(textures), rotationFor(facing), facing.getName());
    }

    @Nullable
    private static ResourceLocation toModelLocation(@Nullable String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            ResourceLocation location = new ResourceLocation(raw.trim());
            String path = location.getPath();
            if (!path.startsWith("block/") && !path.startsWith("item/")) {
                path = "block/" + path;
            }
            return new ResourceLocation(location.getNamespace(), path);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static Map<String, ResourceLocation> toTextureLocations(Map<String, String> textures) {
        if (textures == null || textures.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, ResourceLocation> out = new LinkedHashMap<String, ResourceLocation>();
        for (Map.Entry<String, String> entry : textures.entrySet()) {
            try {
                if (entry.getKey() != null && entry.getValue() != null) {
                    out.put(entry.getKey(), new ResourceLocation(entry.getValue()));
                }
            } catch (RuntimeException ignored) {
                // Invalid config is rejected by the loader; keep a defensive renderer fallback.
            }
        }
        return out;
    }

    private static MachineBlockDefinition.RenderState resolveState(@Nullable OneBlockRenderState state) {
        if (state == null || !state.formed) {
            return MachineBlockDefinition.RenderState.UNFORMED;
        }
        return state.working ? MachineBlockDefinition.RenderState.WORKING : MachineBlockDefinition.RenderState.IDLE;
    }

    @Nullable
    private static MachineBlockDefinition.TextureLevel selectTextureLevel(MachineBlockDefinition block,
                                                                           @Nullable OneBlockRenderState state) {
        if (state == null || block.getTextureLevels().isEmpty()) {
            return null;
        }
        MachineBlockDefinition.TextureLevel selected = null;
        for (MachineBlockDefinition.TextureLevel level : block.getTextureLevels()) {
            double ratio = ratioFor(level.getContent(), state);
            if (ratio < level.getMinFillRatio()) {
                continue;
            }
            if (selected == null || level.getMinFillRatio() > selected.getMinFillRatio()) {
                selected = level;
            }
        }
        return selected;
    }

    private static double ratioFor(String content, OneBlockRenderState state) {
        if ("fluid".equals(content)) {
            return state.fluidFillRatio;
        }
        if ("gas".equals(content)) {
            return state.gasFillRatio;
        }
        if ("energy".equals(content)) {
            return state.energyFillRatio;
        }
        return 0.0D;
    }

    private static ModelRotation rotationFor(EnumFacing facing) {
        if (facing == EnumFacing.SOUTH) {
            return ModelRotation.X0_Y180;
        }
        if (facing == EnumFacing.WEST) {
            return ModelRotation.X0_Y270;
        }
        if (facing == EnumFacing.EAST) {
            return ModelRotation.X0_Y90;
        }
        return ModelRotation.X0_Y0;
    }

    private static EnumFacing facing(@Nullable IBlockState state) {
        if (state != null && state.getPropertyKeys().contains(BlockSingleBlockMachineController.FACING)) {
            return state.getValue(BlockSingleBlockMachineController.FACING);
        }
        return EnumFacing.NORTH;
    }

    @Nullable
    private static OneBlockRenderState extractRenderState(IBlockState state) {
        if (!(state instanceof IExtendedBlockState)) {
            return null;
        }
        IExtendedBlockState extended = (IExtendedBlockState) state;
        if (!extended.getUnlistedNames().contains(OneBlockModelState.RENDER_STATE)) {
            return null;
        }
        return extended.getValue(OneBlockModelState.RENDER_STATE);
    }

    private final class OneBlockItemOverrides extends ItemOverrideList {
        private OneBlockItemOverrides() {
            super(Collections.emptyList());
        }

        @Override
        public IBakedModel handleItemState(IBakedModel originalModel,
                                           ItemStack stack,
                                           @Nullable net.minecraft.world.World world,
                                           @Nullable net.minecraft.entity.EntityLivingBase entity) {
            IBakedModel resolved = resolveItemModel(stack);
            return resolved == null ? OneBlockBakedModel.this : resolved;
        }
    }
}
