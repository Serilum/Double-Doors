package com.serilum.doubledoors.util;

import com.serilum.collective.functions.BlockPosFunctions;
import com.serilum.collective.functions.DataFunctions;
import com.serilum.collective.services.Services;
import com.serilum.doubledoors.config.ConfigHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.io.File;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

public class Util {
	public static boolean isDoorBlock(BlockState blockState) {
		return isDoorBlock(blockState.getBlock());
	}
	public static boolean isDoorBlock(Block block) {
		boolean isEnabledDoorBlock = (block instanceof DoorBlock && ConfigHandler.enableDoors) || (block instanceof TrapDoorBlock && ConfigHandler.enableTrapdoors) || (block instanceof FenceGateBlock && ConfigHandler.enableFenceGates);
		if (!isEnabledDoorBlock) {
			return false;
		}

		return !isBlacklisted(block);
	}

	public static boolean isRedstoneSwitch(BlockState blockState) {
		Block block = blockState.getBlock();
		return block instanceof PressurePlateBlock || block instanceof WeightedPressurePlateBlock || block instanceof ButtonBlock || block instanceof LeverBlock;
	}

	public static boolean isSwitchOn(BlockState switchState) {
		if (switchState.getBlock() instanceof WeightedPressurePlateBlock) {
			return switchState.getValue(BlockStateProperties.POWER) > 0;
		}

		return switchState.getValue(BlockStateProperties.POWERED);
	}

	public static boolean isDoorNextToActiveSwitch(Level level, BlockPos doorPos, BlockState doorState) {
		if (isNextToActiveSwitch(level, doorPos)) {
			return true;
		}

		return doorState.getBlock() instanceof DoorBlock && isNextToActiveSwitch(level, getOtherHalfPos(doorPos, doorState));
	}

	private static boolean isNextToActiveSwitch(Level level, BlockPos pos) {
		for (BlockPos aroundPos : BlockPos.betweenClosed(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1)) {
			BlockState aroundState = level.getBlockState(aroundPos);
			if (isRedstoneSwitch(aroundState) && isSwitchOn(aroundState)) {
				return true;
			}
		}

		return false;
	}

	public static boolean isPoweredByRedstone(Level level, BlockPos doorPos, BlockState doorState) {
		if (level.hasNeighborSignal(doorPos)) {
			return true;
		}

		return doorState.getBlock() instanceof DoorBlock && level.hasNeighborSignal(getOtherHalfPos(doorPos, doorState));
	}

	private static BlockPos getOtherHalfPos(BlockPos doorPos, BlockState doorState) {
		if (doorState.getValue(DoorBlock.HALF).equals(DoubleBlockHalf.UPPER)) {
			return doorPos.below();
		}

		return doorPos.above();
	}

	private static boolean isBlacklisted(Block block) {
		if (ConfigHandler.doorBlockBlacklist.isBlank()) {
			return false;
		}

		String blockId = BuiltInRegistries.BLOCK.getKey(block).toString();
		for (String blacklistedId : ConfigHandler.doorBlockBlacklist.split(",")) {
			if (blacklistedId.strip().equals(blockId)) {
				return true;
			}
		}
		return false;
	}

	public static boolean processDoor(Player player, Level level, BlockPos blockPos, BlockState blockState, Boolean isOpen) {
		Block block = blockState.getBlock();
		if (block instanceof DoorBlock) {
			if (blockState.getValue(DoorBlock.HALF).equals(DoubleBlockHalf.UPPER)) {
				blockPos = blockPos.below().immutable();
				blockState = level.getBlockState(blockPos);
			}
		}

		if (!blockState.hasProperty(BlockStateProperties.OPEN)) {
			return false;
		}

		if (isOpen == null) {
			isOpen = blockState.getValue(BlockStateProperties.OPEN);
		}

		Direction facing = null;
		if (block instanceof FenceGateBlock) {
			facing = blockState.getValue(FenceGateBlock.FACING);
		}
		
		int yOffset = 0;
		if (!(block instanceof DoorBlock)) {
			yOffset = 1;
		}
		
		List<BlockPos> posToOpenList = recursivelyOpenDoors(new ArrayList<>(Arrays.asList(blockPos.immutable())), new ArrayList<>(), level, blockPos, blockPos, block, yOffset);
		if (posToOpenList.size() <= 1) {
			return false;
		}

		for (BlockPos toOpenBlockPos : posToOpenList) {
			if (toOpenBlockPos.equals(blockPos)) {
				continue;
			}

			BlockState oBlockState = level.getBlockState(toOpenBlockPos);
			Block oBlock = oBlockState.getBlock();

			if (player == null && !isOpen && isPoweredByRedstone(level, toOpenBlockPos, oBlockState)) {
				continue;
			}

			switch (block) {
				case DoorBlock doorBlock -> {
					if (!ConfigHandler.enableDoors) {
						continue;
					}

					if (oBlock instanceof DoorBlock oDoorBlock) {
						oDoorBlock.setOpen(player, level, oBlockState, toOpenBlockPos, isOpen);
					}
				}
				case TrapDoorBlock trapDoorBlock -> {
					if (!ConfigHandler.enableTrapdoors) {
						continue;
					}

					level.setBlock(toOpenBlockPos, oBlockState.setValue(BlockStateProperties.OPEN, isOpen), 10);
				}
				case FenceGateBlock fenceGateBlock -> {
					if (!ConfigHandler.enableFenceGates) {
						continue;
					}

					Direction oFacing = oBlockState.getValue(FenceGateBlock.FACING);
					if (oFacing.equals(facing) || oFacing.getOpposite().equals(facing)) {
						level.setBlock(toOpenBlockPos, oBlockState.setValue(DoorBlock.OPEN, isOpen).setValue(FenceGateBlock.FACING, facing), 10);
					}
				}
				default -> {
				}
			}
		}

		if (player != null && !level.isClientSide()) {
			player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
		}

		return posToOpenList.size() > 1;
	}
	
	private static List<BlockPos> recursivelyOpenDoors(List<BlockPos> posToOpenList, List<BlockPos> ignoreOpenList, Level level, BlockPos originalBlockPos, BlockPos blockPos, Block block, int yOffset) {
		Iterator<BlockPos> blocksaround = BlockPos.betweenClosedStream(blockPos.getX()-1, blockPos.getY()-yOffset, blockPos.getZ()-1, blockPos.getX()+1, blockPos.getY()+yOffset, blockPos.getZ()+1).iterator();
		while (blocksaround.hasNext()) {
			BlockPos bpa = blocksaround.next();
			if (posToOpenList.contains(bpa)) {
				continue;
			}
			
			if (!BlockPosFunctions.withinDistance(originalBlockPos, bpa, ConfigHandler.recursiveOpeningMaxBlocksDistance)) {
				continue;
			}
			
			BlockState oBlockState = level.getBlockState(bpa);
			Block oBlock = oBlockState.getBlock();
			if (Util.isDoorBlock(oBlockState)) {
				if (oBlock.getName().equals(block.getName())) {
					posToOpenList.add(bpa.immutable());
					
					if (ConfigHandler.enableRecursiveOpening) {
						recursivelyOpenDoors(posToOpenList, ignoreOpenList, level, originalBlockPos, bpa, block, yOffset);
					}
					continue;
				}
			}
			
			ignoreOpenList.add(bpa.immutable());
		}
		
		return posToOpenList;
	}


	public static void checkForOtherModdedDoubleDoorFunctionality() {
		if (!ConfigHandler.enableModIncompatibilityCheck) {
			return;
		}

		try {
			if (Services.MODLOADER.isModLoaded("quark")) {
				String quarkConfigPath = DataFunctions.getGameConfigDirectory() + File.separator + "quark-common.toml";
				File quarkConfig = new File(quarkConfigPath);

				if (quarkConfig.exists()) {
					List<String> doorConfigKeys = Arrays.asList("\"Double Door Opening\"", "\"Enable Doors\"", "\"Enable Fence Gates\"");
					String quarkConfigContent = Files.readString(Path.of(quarkConfigPath), StandardCharsets.UTF_8);

					boolean writeOutput = false;

					StringBuilder output = new StringBuilder();
					for (String line : quarkConfigContent.split("\n")) {
						if (!output.isEmpty()) {
							output.append("\n");
						}

						for (String doorConfigKey : doorConfigKeys) {
							if (line.contains(doorConfigKey)) {
								if (line.contains("true")) {
									line = line.replace("true", "false");
									writeOutput = true;
									break;
								}
							}
						}

						output.append(line);
					}

					if (writeOutput) {
						try (PrintWriter printWriter = new PrintWriter(quarkConfigPath)) {
							printWriter.println(output);
						}
					}
				}
				else {
					String quarkConfigIfNewInstance = "[tweaks]\n	\"Double Door Opening\" = false\n\n	[tweaks.double_door_opening]\n		\"Enable Doors\" = false\n		\"Enable Fence Gates\" = false\n		\"Ignore Anti Overlap\" = false";

					try (PrintWriter printWriter = new PrintWriter(quarkConfigPath)) {
						printWriter.println(quarkConfigIfNewInstance);
					}
				}
			}
		}
		catch (Exception ignored) { }
	}
}
