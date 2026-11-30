package pl.bbingame;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import pl.bbingame.ItemStore.ItemDef;

import java.util.ArrayList;
import java.util.List;

/** Buduje ItemStack z definicji przedmiotu. */
public final class ItemFactory {
    private ItemFactory() {}

    public static ItemStack build(ItemDef d) {
        Item item = Registries.ITEM.get(Identifier.of(d.base));
        ItemStack st = new ItemStack(item);
        st.set(DataComponentTypes.CUSTOM_NAME, Text.literal(d.name.replace('&', '§')).styled(s -> s.withItalic(false)));
        List<Text> lore = new ArrayList<>();
        for (String l : d.lore) lore.add(Text.literal(l.replace('&', '§')).styled(s -> s.withItalic(false)));
        if (!lore.isEmpty()) st.set(DataComponentTypes.LORE, new LoreComponent(lore));
        st.set(DataComponentTypes.CUSTOM_MODEL_DATA,
                new CustomModelDataComponent(List.of((float) d.cmd), List.of(), List.of(), List.of()));
        NbtCompound n = new NbtCompound();
        n.putString("bbitem", d.id);
        st.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n));
        return st;
    }
}
