package com.megabonk.launcher;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.InputType;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import java.util.Locale;
import org.json.*;

/** Touch and D-pad accessible editor. Edits are drafts until Save succeeds. */
final class LauncherControllerPanel {
    private final SplitDataLauncher a;
    private final boolean es;
    private JSONObject settings;
    private final LinearLayout panel, sticks;
    private TextView status;
    private final int ink = Color.rgb(238,231,244);
    private final String[] actions;
    static View create(SplitDataLauncher a, boolean es, LinearLayout sticks) { return new LauncherControllerPanel(a, es, sticks).panel; }
    private LauncherControllerPanel(SplitDataLauncher activity, boolean spanish, LinearLayout stickPanel) {
        sticks=stickPanel;
        a=activity; es=spanish; panel=column();
        actions=es ? new String[]{"Ninguna","Saltar","Saltar (ignorar saltos extra)","Usar","Deslizar","Apuntar","Mapa","Correr por paredes","Reinicio rápido"}
            : new String[]{"None","Jump","Jump (Ignore Extra Jumps)","Interact","Slide","Aim","Map overlay","Wallrun","Quick reset"};
        try { settings=LauncherControllerRules.load(a); render(); }
        catch(Exception e) { panel.addView(text(es ? "No se pudo leer la configuración del mando. No se modificó el archivo." : "Could not read controller settings. The file was left unchanged.")); }
    }
    private LinearLayout column() { LinearLayout l=new LinearLayout(a); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private TextView text(String s) { TextView t=new TextView(a);t.setText(s);t.setTextColor(ink);a.bodyType(t);t.setPadding(0,a.dp(5),0,a.dp(5));return t; }
    private Button button(String s,Runnable run) { Button b=new Button(a);b.setText(s);a.styleButton(b,false);b.setOnClickListener(v->run.run());return b; }
    private CheckBox check(String s,boolean value) { CheckBox c=new CheckBox(a);c.setText(s);a.bodyType(c);c.setTextColor(ink);c.setButtonTintList(ColorStateList.valueOf(ink));c.setChecked(value);return c; }
    private String tr(String en,String spanish) { return es ? spanish : en; }
    private void render() {
        panel.removeAllViews();
        sticks.removeAllViews();
        renderSticks();
        panel.addView(a.cardTitle(tr("Tap and hold", "Pulsar y mantener")));
        CheckBox master=check(tr("Use custom in-game actions","Usar acciones personalizadas"),settings.optBoolean("enabled"));panel.addView(master);
        master.setOnCheckedChangeListener((v,on)->{
            try { JSONObject draft=new JSONObject(settings.toString());draft.put("enabled",on);LauncherControllerRules.save(a,draft);settings=draft;saved(); }
            catch(Exception e) { master.setOnCheckedChangeListener(null);master.setChecked(settings.optBoolean("enabled"));render();notSaved(); }
        });
        for (int start=0; start<LauncherControllerRules.BUTTONS.length; start+=2) {
            LinearLayout row = new LinearLayout(a);
            panel.addView(row, a.buttonParams());
            for (int i=start; i<Math.min(start+2, LauncherControllerRules.BUTTONS.length); i++) {
                final int index=i;
                JSONObject rule=find(i);
                String summary=rule==null || !rule.optBoolean("enabled") ? tr("Default", "Del juego")
                    : actions[rule.optInt("tapAction")]+" / "+actions[rule.optInt("holdAction")];
                Button binding=button(LauncherControllerRules.BUTTONS[i]+"  ·  "+summary, () -> edit(index));
                binding.setContentDescription(name(i)+", "+summary);
                binding.setMaxLines(2);
                if(rule!=null && rule.optBoolean("enabled"))
                    binding.setAutoSizeTextTypeUniformWithConfiguration(11, 16, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0,-1,1);
                if (i!=start) cell.setMarginStart(a.dp(6));
                row.addView(binding, cell);
            }
        }
        status=text("");
        status.setVisibility(View.GONE);
        sticks.addView(status);
    }
    private String name(int button) {
        String name=LauncherControllerRules.BUTTONS[button];
        return button==8?name+tr(" (left stick click)"," (clic del stick izquierdo)"):button==9?name+tr(" (right stick click)"," (clic del stick derecho)"):name;
    }
    private void renderSticks() {
        a.divider(sticks,10);sticks.addView(a.cardTitle(tr("Controller sticks","Sticks del mando")));
        int x=settings.optInt("lookAxisX",-1),y=settings.optInt("lookAxisY",-1);
        sticks.addView(button(tr("Right stick (camera)","Stick derecho (cámara)")+" — "+(x<0?tr("Automatic","Automático"):axis(x)+" / "+axis(y)),this::detectRightStick),a.buttonParams());
        sticks.addView(text(tr("Select to set the camera axes.", "Elegí los ejes de la cámara.")));
        CheckBox digital=check(tr("Left stick moves like WASD","Mover el stick izquierdo como WASD"),settings.optBoolean("digitalMove"));sticks.addView(digital);
        digital.setOnCheckedChangeListener((v,on)->{
            try { JSONObject draft=new JSONObject(settings.toString());draft.put("digitalMove",on);LauncherControllerRules.save(a,draft);settings=draft;saved(); }
            catch(Exception e) { render();notSaved(); }
        });
        sticks.addView(text(tr("WASD uses eight directions at full speed.", "WASD usa ocho direcciones a máxima velocidad.")));
    }
    private static String axis(int axis) { return MotionEvent.axisToString(axis).replace("AXIS_",""); }
    private void detectRightStick() {
        LinearLayout form=column();form.setPadding(a.dp(18),a.dp(4),a.dp(18),0);
        TextView step=text("");step.setTextSize(16);form.addView(step);
        TextView seen=text(tr("No stick movement yet.","Todavía no se detectó movimiento.")+"\n");form.addView(seen);
        form.addView(text(tr("Do not touch the triggers. If nothing changes on a handheld, turn off its own screen or touch mapping: it takes over the stick before apps see it.","No toques los gatillos. Si no cambia nada en una consola portátil, desactivá su mapeo táctil o de pantalla: usa el stick antes de que llegue a las apps.")));
        Runnable right=()->step.setText(tr("1 of 2: push the right stick all the way right, then let go.","1 de 2: llevá el stick derecho hasta la derecha y soltalo."));right.run();
        ScrollView scroll=new ScrollView(a);scroll.addView(form);
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(tr("Set up right stick","Configurar stick derecho")).setView(scroll)
            .setNegativeButton(tr("Cancel","Cancelar"),null).setNeutralButton(tr("Use automatic","Usar automático"),(d,w)->saveRightStick(-1,-1,false,false)).create();
        a.showDialog(dialog);
        LauncherStickDetector detector=new LauncherStickDetector();
        dialog.getWindow().getDecorView().setOnGenericMotionListener((v,event)->{
            if(!event.isFromSource(InputDevice.SOURCE_JOYSTICK)||event.getActionMasked()!=MotionEvent.ACTION_MOVE)return false;
            seen.setText(readings(event));
            if(detector.sample(event)&&detector.done()) {
                dialog.dismiss();saveRightStick(detector.x,detector.y,detector.invertX,detector.invertY);
            } else if(detector.x<0)right.run();
            else step.setText(tr("2 of 2: now push it all the way down.","2 de 2: ahora llevalo hasta abajo."));
            return false;
        });
    }
    /** Shown while setting up, so a report can say what this controller sends. */
    private static String readings(MotionEvent event) {
        InputDevice device=event.getDevice();
        StringBuilder s=new StringBuilder(device==null?"?":device.getName()).append('\n');
        for(int axis:new int[]{MotionEvent.AXIS_Z,MotionEvent.AXIS_RZ,MotionEvent.AXIS_RX,MotionEvent.AXIS_RY,MotionEvent.AXIS_LTRIGGER,MotionEvent.AXIS_RTRIGGER,MotionEvent.AXIS_BRAKE,MotionEvent.AXIS_GAS})
            if(OpenBonkControllerAxes.range(device,axis)!=null||event.getAxisValue(axis)!=0)s.append(axis(axis)).append(String.format(Locale.ROOT," %.2f   ",event.getAxisValue(axis)));
        return s.toString();
    }
    private void saveRightStick(int x,int y,boolean invertX,boolean invertY) {
        try {
            JSONObject draft=new JSONObject(settings.toString());LauncherControllerRules.putRightStick(draft,x,y,invertX,invertY);
            LauncherControllerRules.save(a,draft);settings=draft;render();saved();
        } catch(Exception e) { notSaved(); }
    }
    private void notSaved() { status.setVisibility(View.VISIBLE); status.setText(tr("Could not save changes.","No se pudieron guardar los cambios.")); }
    private JSONObject find(int button) {
        JSONArray rules=settings.optJSONArray("rules");
        for(int i=0;i<rules.length();i++)if(rules.optJSONObject(i).optInt("button")==button)return rules.optJSONObject(i);
        return null;
    }
    private void saved() { status.setVisibility(View.VISIBLE); status.setText(tr("Saved. Applies when you return to the game.","Guardado. Se aplicará al volver al juego.")); }
    private Button actionPicker(LinearLayout form,String label,int[] value) {
        final Button[] b=new Button[1];b[0]=button(label+": "+actions[value[0]],()->{
            AlertDialog dialog=new AlertDialog.Builder(a).setTitle(label).setSingleChoiceItems(actions,value[0],(d,which)->{
                value[0]=which;b[0].setText(label+": "+actions[which]);d.dismiss();
            }).setNegativeButton(tr("Cancel","Cancelar"),null).create();a.showDialog(dialog);
        });form.addView(b[0],a.buttonParams());return b[0];
    }
    private EditText number(LinearLayout form,String label,int value) {
        LinearLayout row=new LinearLayout(a);TextView title=text(label);row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        EditText edit=new EditText(a);edit.setSingleLine(true);edit.setTextColor(ink);edit.setInputType(InputType.TYPE_CLASS_NUMBER);edit.setText(String.valueOf(value));edit.setContentDescription(label);
        row.addView(edit,new LinearLayout.LayoutParams(a.dp(90),-2));form.addView(row);return edit;
    }
    private void edit(int button) {
        try {
            JSONObject old=find(button);JSONObject r=old==null?LauncherControllerRules.rule(button):new JSONObject(old.toString());
            LinearLayout form=column();form.setPadding(a.dp(18),0,a.dp(18),a.dp(8));
            CheckBox enabled=check(tr("Use custom rule for this button","Usar regla para este botón"),r.getBoolean("enabled"));form.addView(enabled);
            form.addView(text(tr("An enabled rule replaces this button's normal gameplay binding. Menu controls are unchanged.","Una regla activa reemplaza la asignación de este botón durante la partida. Los menús no cambian.")));
            int[] tap={r.getInt("tapAction")},hold={r.getInt("holdAction")};
            actionPicker(form,tr("Normal action","Acción normal"),tap);
            CheckBox onPress=check(tr("Start normal action on press (off: short release only)","Iniciar al pulsar (desactivado: solo al soltar una pulsación corta)"),r.getBoolean("tapOnPress"));form.addView(onPress);
            CheckBox keep=check(tr("Keep normal action active during a long hold","Mantener la acción normal durante una pulsación larga"),r.getBoolean("keepTapOnHold"));form.addView(keep);keep.setEnabled(onPress.isChecked());
            onPress.setOnCheckedChangeListener((v,on)->keep.setEnabled(on));
            actionPicker(form,tr("Hold action","Acción al mantener"),hold);
            EditText delay=number(form,tr("Hold delay (100–3000 ms)","Espera al mantener (100–3000 ms)"),r.getInt("holdDelayMs"));
            CheckBox repeat=check(tr("Repeat the hold action (turbo)","Repetir la acción al mantener (turbo)"),r.getBoolean("repeat"));form.addView(repeat);
            EditText duration=number(form,tr("Each press lasts (1–2000 ms)","Duración de cada pulsación (1–2000 ms)"),r.getInt("pressMs"));
            EditText gap=number(form,tr("Gap between presses (20–2000 ms)","Pausa entre pulsaciones (20–2000 ms)"),r.getInt("repeatGapMs"));
            duration.setEnabled(repeat.isChecked());gap.setEnabled(repeat.isChecked());repeat.setOnCheckedChangeListener((v,on)->{duration.setEnabled(on);gap.setEnabled(on);});
            form.addView(text(tr("Repeat timing follows game frames. Releasing the button, opening menus, losing focus or disconnecting stops the rule. Jump actions stay separate; no keyboard keys are simulated.","La repetición sigue los cuadros del juego. Soltar, abrir menús, perder el foco o desconectar detiene la regla. Los saltos son acciones separadas; no se simulan teclas.")));
            TextView error=text("");form.addView(error);ScrollView scroll=new ScrollView(a);scroll.setFillViewport(true);scroll.addView(form);
            AlertDialog dialog=new AlertDialog.Builder(a).setTitle(name(button)+tr(": button rule",": regla del botón")).setView(scroll)
                .setNegativeButton(tr("Cancel","Cancelar"),null).setPositiveButton(tr("Save","Guardar"),null).create();
            a.showDialog(dialog);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try {
                    r.put("enabled",enabled.isChecked()).put("tapAction",tap[0]).put("holdAction",hold[0]).put("tapOnPress",onPress.isChecked()).put("keepTapOnHold",keep.isChecked())
                        .put("holdDelayMs",Integer.parseInt(delay.getText().toString())).put("repeat",repeat.isChecked())
                        .put("pressMs",Integer.parseInt(duration.getText().toString())).put("repeatGapMs",Integer.parseInt(gap.getText().toString()));
                    JSONObject draft=new JSONObject(settings.toString());JSONArray rules=new JSONArray();
                    for(int i=0;i<draft.getJSONArray("rules").length();i++){JSONObject item=draft.getJSONArray("rules").getJSONObject(i);if(item.getInt("button")!=button)rules.put(item);}
                    rules.put(r);draft.put("rules",rules);LauncherControllerRules.validate(draft);LauncherControllerRules.save(a,draft);settings=draft;dialog.dismiss();render();saved();
                    if(!settings.optBoolean("enabled")&&enabled.isChecked())status.setText(tr("Rule saved. Turn on Use custom in-game actions to use it.","Regla guardada. Activá las reglas de botones para usarla."));
                }catch(NumberFormatException|JSONException e){error.setText(tr("Enter whole numbers within the ranges shown. Nothing was saved.","Ingresá números enteros dentro de los límites indicados. No se guardó nada."));scroll.smoothScrollTo(0,form.getHeight());}
                catch(Exception e){error.setText(tr("Could not save changes. Try again.","No se pudieron guardar los cambios. Intentá de nuevo."));}
            });
        }catch(Exception e){status.setText(tr("Could not open this rule.","No se pudo abrir esta regla."));}
    }
}
