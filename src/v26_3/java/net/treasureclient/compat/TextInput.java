package net.treasureclient.compat;

/** 26.3 (SDL): typed letters only arrive while text input is switched on (see TCScreen.added). */
public final class TextInput {
    private TextInput() {}

    public static void start(Object owner) {
        net.minecraft.client.Minecraft.getInstance().textInputManager().startTextInput(owner);
    }

    public static void stop(Object owner) {
        net.minecraft.client.Minecraft.getInstance().textInputManager().stopTextInput(owner);
    }
}
