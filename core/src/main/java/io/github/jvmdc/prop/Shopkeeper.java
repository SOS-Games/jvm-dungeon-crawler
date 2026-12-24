package io.github.jvmdc.prop;

import com.badlogic.ashley.core.Component;
import io.github.jvmdc.run.Shop;

/** The keeper standing in a shop room, holding the shop's stock and purse. */
public final class Shopkeeper implements Component {
    public Shop shop;
}
