package net.felix.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.felix.utilities.Overall.itemviewer.ItemViewerHotkeys;
import net.felix.utilities.Overall.itemviewer.kit.KitEditorMode;
import net.felix.utilities.Overall.itemviewer.search.SearchFieldInput;
import net.felix.utilities.Overall.itemviewer.search.SearchFieldState;
import net.felix.utilities.Overall.itemviewer.ui.FilterOverlayControls;
import net.felix.utilities.Overall.itemviewer.ui.HelpOverlay;
import net.felix.utilities.Overall.itemviewer.ui.ViewerRenderer;
import net.felix.utilities.Overall.itemviewer.ui.ViewerState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mixin für Screen, um Keybind-Handling und Text-Input auch in geöffneten Screens zu ermöglichen
 */
@SuppressWarnings("unused")
@Mixin(Screen.class)
public class ScreenMixin {

    @Inject(method = "isInputCaptured", at = @At("HEAD"), cancellable = true)
    private void cclive$captureViewerSearchInput(CallbackInfoReturnable<Boolean> cir) {
        if (SearchFieldState.isSearchFieldFocused() && ViewerState.isVisible()) {
            cir.setReturnValue(true);
        }
    }

    /**
     * Welt-HUD-Overlays vor dem Inventar-Dim zeichnen, damit sie abgedunkelt dahinter sichtbar bleiben.
     */
    @Inject(method = "extractTransparentBackground", at = @At("HEAD"), cancellable = true)
    private void cclive$renderOverlaysBehindDim(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (net.felix.utilities.DragOverlay.editor.F6MenuBackground.suppressUnderlyingDim()) {
            ci.cancel();
            return;
        }
        net.felix.utilities.Other.hud.HudOverlayVisibility.renderBehindInventoryDim(context);
    }
    
    /**
     * Injiziert in keyPressed, um unseren Item-Viewer-Keybind auch in Screens zu behandeln
     */
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (net.felix.utilities.DragOverlay.keybind.DetailKeybindCapture.blocksModHotkeys()) {
            return;
        }
        int keyCode = event.key();
        int scanCode = event.keycode();
        int modifiers = event.modifiers();

        // Prüfe zuerst ESC für Hilfe-Overlay (höchste Priorität)
        if (keyCode == InputConstants.KEY_ESCAPE) {
            if (HelpOverlay.handleHelpOverlayEscape()) {
                cir.setReturnValue(true);
                return;
            }
            if (FilterOverlayControls.handleFilterOverlayEscape()) {
                cir.setReturnValue(true);
                return;
            }
        }

        if (FilterOverlayControls.handleFilterOverlayKeyPress(keyCode, scanCode, modifiers)) {
            cir.setReturnValue(true);
            return;
        }
        
        // Prüfe dann ob Text-Input für Suchfeld behandelt werden soll (höhere Priorität)
        if (SearchFieldInput.handleSearchFieldKeyPress(keyCode, scanCode, modifiers)) {
            cir.setReturnValue(true);
            return;
        }
        // Prüfe dann ob unser Keybind gedrückt wurde
        if (ItemViewerHotkeys.handleKeyPress(keyCode, scanCode, modifiers)) {
            // Keybind wurde behandelt, verhindere weitere Verarbeitung
            cir.setReturnValue(true);
            return;
        }
        
        // Handle Clipboard toggle hotkey (works in screens)
        if (net.felix.utilities.Overall.clipboard.ClipboardUtility.handleKeyPress(keyCode, scanCode)) {
            cir.setReturnValue(true);
            return;
        }

        // CCLive Chat: Item für Share kopieren (Inventar/Chest)
        if (net.felix.Community.chat.share.ItemShareManager.getInstance().handleKeyPress(keyCode, scanCode)) {
            cir.setReturnValue(true);
            return;
        }

        // DevTools-Hotkeys (Inventar erlaubt; Dedup mit Client-Tick)
        if (net.felix.utilities.Other.devtools.DevToolsHotkeyDispatcher.handleScreenKeyPress(keyCode, scanCode, modifiers)) {
            cir.setReturnValue(true);
            return;
        }

        // Commander (Command-Palette; Strg + Taste, Dedup mit Client-Tick)
        if (net.felix.utilities.Overall.ui.UiCommander.handleScreenKeyPress(keyCode, scanCode, modifiers)) {
            cir.setReturnValue(true);
            return;
        }
        
        // Handle keyboard input for Clipboard quantity text field (nur in AbstractContainerScreens)
        Screen screen = (Screen) (Object) this;
        if (screen instanceof AbstractContainerScreen) {
            if (net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay.handleQuantityTextFieldKeyPress(keyCode, scanCode, modifiers)) {
                cir.setReturnValue(true);
            }
        }
        
        // Clipboard-Hover bei Tab oder F1 ausblenden
        if (keyCode == InputConstants.KEY_TAB || keyCode == InputConstants.KEY_F1) {
            net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay.hideHover();
        }
        
    }
    
    /**
     * Injiziert in render, um Item Viewer auch in nicht-AbstractContainerScreen Screens zu rendern (z.B. Spielerinventar)
     */
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void onRender(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        
        // Prüfe zuerst ob es ein InventoryScreen ist (Spielerinventar)
        // Verwende instanceof für robustere Erkennung (funktioniert auch bei obfuscated class names)
        if (screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen && screen instanceof AbstractContainerScreen<?>) {
            // Prüfe ob das Menü eines der Special Menus No JEI Zeichen enthält
            AbstractContainerScreen<?> handledScreen = (AbstractContainerScreen<?>) screen;
            net.minecraft.network.chat.Component titleText = handledScreen.getTitle();
            String titleWithUnicode = titleText.getString(); // Behält Unicode-Zeichen
            if (net.felix.utilities.Other.glyphs.ZeichenUtility.containsSpecialMenusNoJei(titleWithUnicode)) {
                return; // KEINE JEI UI in diesen speziellen Menüs
            }
            
            Minecraft client = Minecraft.getInstance();
            // Update mouse position
            ViewerState.updateMousePosition(mouseX, mouseY);
            
            // Render Clipboard Overlay (wenn aktiviert)
            net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay.renderInGame(context, mouseX, mouseY, delta);
            
            // Render Clipboard Button Tooltips (Anzahl, Seiten-Navigation)
            net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay.renderButtonTooltips(context, mouseX, mouseY);
            
            // Render Item Viewer (als AbstractContainerScreen behandeln)
            ViewerRenderer.renderItemViewerInScreen(context, client, handledScreen, mouseX, mouseY);
            
            // Rendere AspectOverlay NACH dem ItemViewer, damit es über allen Items liegt
            // (wird nur gerendert wenn Shift gedrückt und ItemViewer aktiv ist)
            if (ViewerState.isVisible()) {
                net.felix.utilities.Overall.aspekte.overlay.AspectOverlay.renderForeground(context);
            }
            
            // Hilfe folgt erst am Ende von InventoryScreen.extractRenderState.
            
            // Rendere minimierten Button (rechts unten), wenn minimiert - nach allem anderen, damit er über dem dunklen Hintergrund liegt
            ViewerRenderer.renderMinimizedButtonIfNeeded(context);
            
            // Render F6 button (bottom left corner)
            if (net.felix.utilities.DragOverlay.editor.OverlayEditorButtonUtility.shouldShowButton(handledScreen)) {
                net.felix.utilities.DragOverlay.editor.OverlayEditorButtonUtility.renderButton(context, handledScreen, mouseX, mouseY);
            }
            
            return;
        }
        
        // Kit-Editor: Aspekt-Overlay über dem zentrierten Editor-Panel
        if (screen instanceof net.felix.utilities.Town.kits.editor.CustomKitEditorScreen) {
            if (ViewerState.isVisible()) {
                net.felix.utilities.Overall.aspekte.overlay.AspectOverlay.renderForeground(context);
            }
            return;
        }

        // Alle anderen Screens (inkl. andere AbstractContainerScreens) werden nicht hier behandelt
        // AbstractContainerScreens (Kisten, etc.) werden im AbstractContainerScreenMixin behandelt
    }
    
    /**
     * Injiziert in removed, um das Hilfe-Overlay zu schließen, wenn der Screen geschlossen wird
     */
    @Inject(method = "removed", at = @At("HEAD"))
    private void onRemoved(CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        if (screen instanceof net.felix.utilities.Town.kits.editor.CustomKitEditorScreen) {
            KitEditorMode.stopKitEditorMode();
        }
        SearchFieldState.blurSearchFieldFocus();
        HelpOverlay.closeHelpOverlay();
        FilterOverlayControls.closeFilterOverlay();
        net.felix.utilities.Overall.searchbar.SearchBarUtility.blurSearchBarFocus();
        if (screen instanceof AbstractContainerScreen) {
            net.felix.utilities.Overall.clipboard.overlay.ClipboardDraggableOverlay.finalizeQuantityTextField();
        }
    }
}
