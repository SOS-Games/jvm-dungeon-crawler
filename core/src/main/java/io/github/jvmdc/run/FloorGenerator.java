package io.github.jvmdc.run;

import io.github.sosgames.engine.procgen.dungeon.LayoutConfig;
import io.github.sosgames.engine.procgen.dungeon.Layouts;
import io.github.sosgames.engine.procgen.dungeon.common.Dungeon;
import io.github.sosgames.engine.procgen.dungeon.common.PlacementRules;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateLibrary;
import io.github.sosgames.engine.procgen.dungeon.template.TemplateStitchConfig;

import java.util.List;
import java.util.Set;

/**
 * Generates the floor a run plan asks for. Template slots stitch authored rooms when a library
 * is available and generation succeeds; everything else (accretion slots, fixed slots for now,
 * missing libraries, stitching failures) falls back to the accretion generator with the same
 * per-floor seed, so a floor plan alone never breaks the app.
 */
public final class FloorGenerator {
    private FloorGenerator() {
    }

    public static Dungeon generate(RunState run, TemplateLibrary templates) {
        FloorPlan plan = run.plan();
        if ("template".equals(plan.layout) && templates != null && !templates.templates().isEmpty()) {
            try {
                return Layouts.of("template", stitchConfig(plan, templates))
                        .generate(LayoutConfig.attached(), plan.floorSeed);
            } catch (RuntimeException failure) {
                System.err.println("template layout failed for floor " + plan.floorIndex
                        + " (" + failure.getMessage() + "); falling back to accretion");
            }
        }
        return Layouts.of("accretion").generate(LayoutConfig.attached(), plan.floorSeed);
    }

    static TemplateStitchConfig stitchConfig(FloorPlan plan, TemplateLibrary library) {
        TemplateStitchConfig.Builder builder = TemplateStitchConfig.builder(library)
                .startRole("start")
                .fillRoles(List.of("normal", "junction"))
                .exitRole("exit")
                .placementRules(PlacementRules.builder()
                        .excludedExitTags(Set.of("treasure", "secret_exit", "no-exit"))
                        .build())
                .maxRooms(plan.maxRooms > 0 ? plan.maxRooms : 12);
        if (plan.minRooms > 0) {
            builder.minRooms(plan.minRooms);
        }
        if (plan.subroomDepth > 0) {
            builder.maxSubroomDepth(plan.subroomDepth);
        }
        return builder.build();
    }
}
