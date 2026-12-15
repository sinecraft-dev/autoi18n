package dev.sinecraft.autoi18n.client;

import dev.sinecraft.autoi18n.core.AutoI18nConstants;
import dev.sinecraft.autoi18n.core.GeneratedPackBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Adds config/autoi18n/generated as a required, top-priority client resource pack.
 * BuiltInPackSourceMixin calls this after vanilla/Fabric built-in pack discovery, so the
 * generated pack is picked up on the initial load and again on every PackRepository.reload().
 */
public final class GeneratedPackInjector {
	public static final String PACK_ID = "autoi18n_generated";
	private static final Logger LOGGER = LoggerFactory.getLogger("autoi18n");

	private static final PackSource PACK_SOURCE = new PackSource() {
		@Override
		public Component decorate(Component packName) {
			return Component.empty().append(packName).append(" ").append(Component.translatable("autoi18n.pack.source"));
		}

		@Override
		public boolean shouldAddAutomatically() {
			return true;
		}
	};

	private GeneratedPackInjector() {
	}

	public static Path generatedDirectory() {
		return FabricLoader.getInstance().getGameDir().resolve(AutoI18nConstants.ROOT_DIRECTORY).resolve("generated");
	}

	public static void addGeneratedPack(Consumer<Pack> consumer) {
		try {
			Path generated = generatedDirectory();
			GeneratedPackBuilder.ensurePackMeta(generated);
			PackLocationInfo location = new PackLocationInfo(PACK_ID, Component.translatable("autoi18n.pack.name"),
				PACK_SOURCE, Optional.empty());
			PackSelectionConfig selection = new PackSelectionConfig(true, Pack.Position.TOP, false);
			Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
				@Override
				public PackMetadataResources openMetadata(PackLocationInfo packLocation) {
					return new PathPackResources(packLocation, generated);
				}

				@Override
				public Stream<PackResources> openResources(PackLocationInfo packLocation, Pack.Metadata metadata) {
					return Stream.of(new PathPackResources(packLocation, generated));
				}
			};
			Pack pack = Pack.readMetaAndCreate(location, supplier, PackType.CLIENT_RESOURCES, selection);
			if (pack != null) {
				consumer.accept(pack);
				LOGGER.debug("Injected AutoI18n generated resource pack from {}", generated);
			} else {
				LOGGER.warn("AutoI18n generated resource pack metadata was rejected; check {}", generated.resolve("pack.mcmeta"));
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("AutoI18n could not inject its generated resource pack: {}", e.getClass().getSimpleName());
		}
	}
}
