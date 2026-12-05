extends Node3D

const PLAYER_SCRIPT = preload("res://scripts/player.gd")
const LAKE_TARGET := 250000.0

var player: LakePlayer
var water_mesh: MeshInstance3D
var money := 0.0
var total_removed := 0.0
var carried := 0.0
var capacity := 18.0
var pump_rate := 2.0
var pump_level := 0
var auto_pumps := 0
var auto_rate := 0.0
var pumping := false
var hud: CanvasLayer
var stats_label: Label
var hint_label: Label
var progress_bar: ProgressBar
var pump_button: Button
var shop_panel: VBoxContainer

func _ready() -> void:
    _setup_input()
    _build_world()
    _spawn_player()
    _build_hud()
    _refresh_hud()

func _process(delta: float) -> void:
    var near_water := player.global_position.distance_to(Vector3(0, 0, 18)) < 14.0
    pumping = Input.is_action_pressed("pump")
    if Input.is_action_just_pressed("interact"):
        _interact()
    if near_water and pumping and total_removed < LAKE_TARGET:
        var amount: float = minf(pump_rate * delta, capacity - carried)
        if amount > 0.0:
            carried += amount
    if auto_pumps > 0 and total_removed < LAKE_TARGET:
        var automated: float = minf(auto_rate * auto_pumps * delta, LAKE_TARGET - total_removed)
        total_removed += automated
        money += automated * 0.035
    _update_water()
    _refresh_hud()

func _setup_input() -> void:
    _add_key_action("move_left", KEY_A, KEY_LEFT)
    _add_key_action("move_right", KEY_D, KEY_RIGHT)
    _add_key_action("move_forward", KEY_W, KEY_UP)
    _add_key_action("move_back", KEY_S, KEY_DOWN)
    _add_key_action("pump", KEY_SPACE)
    _add_key_action("interact", KEY_E, KEY_ENTER)
    _add_pad_button("move_left", JOY_BUTTON_DPAD_LEFT)
    _add_pad_button("move_right", JOY_BUTTON_DPAD_RIGHT)
    _add_pad_button("move_forward", JOY_BUTTON_DPAD_UP)
    _add_pad_button("move_back", JOY_BUTTON_DPAD_DOWN)
    _add_pad_button("pump", JOY_BUTTON_RIGHT_SHOULDER)
    _add_pad_axis("pump", JOY_AXIS_TRIGGER_RIGHT, 1.0)
    _add_pad_button("interact", JOY_BUTTON_A)
    _add_pad_axis("move_left", JOY_AXIS_LEFT_X, -1.0)
    _add_pad_axis("move_right", JOY_AXIS_LEFT_X, 1.0)
    _add_pad_axis("move_forward", JOY_AXIS_LEFT_Y, -1.0)
    _add_pad_axis("move_back", JOY_AXIS_LEFT_Y, 1.0)

func _add_key_action(action: String, key: Key, alternate: Key = KEY_NONE) -> void:
    if not InputMap.has_action(action):
        InputMap.add_action(action)
    var event := InputEventKey.new()
    event.physical_keycode = key
    InputMap.action_add_event(action, event)
    if alternate != KEY_NONE:
        var second := InputEventKey.new()
        second.physical_keycode = alternate
        InputMap.action_add_event(action, second)

func _add_pad_button(action: String, button: JoyButton) -> void:
    var event := InputEventJoypadButton.new()
    event.button_index = button
    InputMap.action_add_event(action, event)

func _add_pad_axis(action: String, axis: JoyAxis, value: float) -> void:
    var event := InputEventJoypadMotion.new()
    event.axis = axis
    event.axis_value = value
    InputMap.action_add_event(action, event)

func _material(color: Color, roughness := 0.85, metallic := 0.0) -> StandardMaterial3D:
    var m := StandardMaterial3D.new()
    m.albedo_color = color
    m.roughness = roughness
    m.metallic = metallic
    return m

func _box(parent: Node3D, size: Vector3, pos: Vector3, color: Color, name := "Block") -> MeshInstance3D:
    var node := MeshInstance3D.new()
    node.name = name
    var mesh := BoxMesh.new()
    mesh.size = size
    node.mesh = mesh
    node.position = pos
    node.material_override = _material(color)
    parent.add_child(node)
    return node

func _build_world() -> void:
    var world_env := WorldEnvironment.new()
    var env := Environment.new()
    env.background_mode = Environment.BG_SKY
    env.sky = Sky.new()
    env.sky.sky_material = ProceduralSkyMaterial.new()
    env.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
    env.ambient_light_energy = 0.75
    env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
    world_env.environment = env
    add_child(world_env)

    var sun := DirectionalLight3D.new()
    sun.rotation_degrees = Vector3(-48, -32, 0)
    sun.light_energy = 1.35
    sun.shadow_enabled = true
    add_child(sun)

    _box(self, Vector3(100, 1, 100), Vector3(0, -0.65, 0), Color(0.31, 0.48, 0.28), "Island")
    var ground_body := StaticBody3D.new()
    ground_body.position = Vector3(0, -0.65, 0)
    var ground_collision := CollisionShape3D.new()
    var ground_shape := BoxShape3D.new()
    ground_shape.size = Vector3(100, 1, 100)
    ground_collision.shape = ground_shape
    ground_body.add_child(ground_collision)
    add_child(ground_body)

    _box(self, Vector3(48, 0.15, 34), Vector3(0, -0.05, 0), Color(0.72, 0.68, 0.48), "LakeBed")
    water_mesh = MeshInstance3D.new()
    var water := BoxMesh.new()
    water.size = Vector3(46, 0.35, 32)
    water_mesh.mesh = water
    water_mesh.position = Vector3(0, 0.48, 0)
    var water_mat := _material(Color(0.08, 0.48, 0.72, 0.82), 0.18, 0.12)
    water_mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
    water_mat.metallic = 0.18
    water_mesh.material_override = water_mat
    add_child(water_mesh)

    for i in range(9):
        var x := -34.0 + float(i) * 8.5
        var hill := MeshInstance3D.new()
        var sphere := SphereMesh.new()
        sphere.radius = 5.0 + float(i % 3)
        sphere.height = 8.0 + float(i % 3) * 2.0
        hill.mesh = sphere
        hill.position = Vector3(x, 1.2, -25.0 - float(i % 2) * 5.0)
        hill.material_override = _material(Color(0.24 + float(i % 2) * 0.04, 0.39, 0.25))
        add_child(hill)

    _box(self, Vector3(5, 0.45, 10), Vector3(0, 0.15, 19), Color(0.43, 0.29, 0.17), "Dock")
    for i in range(4):
        _box(self, Vector3(0.35, 1.2, 0.35), Vector3(-2.0 + i * 1.3, -0.3, 23.0), Color(0.31, 0.20, 0.12), "DockPost")
    _box(self, Vector3(3.2, 2.6, 3.2), Vector3(7, 1.0, 17), Color(0.78, 0.82, 0.82), "WaterTank")
    _box(self, Vector3(4.5, 2.5, 3.5), Vector3(12, 1.0, 20), Color(0.78, 0.52, 0.25), "PumpShed")
    _box(self, Vector3(4.8, 0.35, 3.8), Vector3(12, 2.45, 20), Color(0.35, 0.25, 0.18), "ShedRoof")

    for i in range(18):
        var angle := TAU * float(i) / 18.0
        var x := cos(angle) * 34.0
        var z := sin(angle) * 29.0
        _box(self, Vector3(0.45, 2.2, 0.45), Vector3(x, 0.45, z), Color(0.34, 0.22, 0.13), "TreeTrunk")
        var crown := MeshInstance3D.new()
        var crown_mesh := SphereMesh.new()
        crown_mesh.radius = 1.6
        crown_mesh.height = 3.0
        crown.mesh = crown_mesh
        crown.position = Vector3(x, 2.5, z)
        crown.material_override = _material(Color(0.16, 0.39 + float(i % 3) * 0.04, 0.20))
        add_child(crown)

func _spawn_player() -> void:
    player = PLAYER_SCRIPT.new()
    player.name = "Player"
    player.position = Vector3(0, -0.15, 26)
    add_child(player)

func _build_hud() -> void:
    hud = CanvasLayer.new()
    add_child(hud)
    var root := Control.new()
    root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
    hud.add_child(root)

    var title := Label.new()
    title.text = "EMPTY THE LAKE"
    title.position = Vector2(26, 18)
    title.add_theme_font_size_override("font_size", 28)
    title.add_theme_color_override("font_color", Color(0.96, 0.98, 1))
    root.add_child(title)

    stats_label = Label.new()
    stats_label.position = Vector2(28, 62)
    stats_label.add_theme_font_size_override("font_size", 18)
    stats_label.add_theme_color_override("font_color", Color(0.94, 0.97, 1))
    root.add_child(stats_label)

    progress_bar = ProgressBar.new()
    progress_bar.position = Vector2(28, 112)
    progress_bar.size = Vector2(330, 18)
    progress_bar.max_value = LAKE_TARGET
    root.add_child(progress_bar)

    hint_label = Label.new()
    hint_label.position = Vector2(28, 143)
    hint_label.add_theme_font_size_override("font_size", 15)
    hint_label.add_theme_color_override("font_color", Color(1.0, 0.93, 0.73))
    root.add_child(hint_label)

    shop_panel = VBoxContainer.new()
    shop_panel.position = Vector2(28, 190)
    shop_panel.custom_minimum_size = Vector2(245, 0)
    root.add_child(shop_panel)
    _shop_button("Améliorer la pompe  —  40 $", _upgrade_pump)
    _shop_button("Agrandir le réservoir  —  60 $", _upgrade_capacity)
    _shop_button("Installer une pompe auto  —  250 $", _buy_auto_pump)

    pump_button = Button.new()
    pump_button.text = "MAINTENIR POUR POMPER"
    pump_button.position = Vector2(-285, -105)
    pump_button.anchor_left = 1.0
    pump_button.anchor_top = 1.0
    pump_button.anchor_right = 1.0
    pump_button.anchor_bottom = 1.0
    pump_button.size = Vector2(255, 76)
    pump_button.add_theme_font_size_override("font_size", 18)
    pump_button.button_down.connect(func(): Input.action_press("pump"))
    pump_button.button_up.connect(func(): Input.action_release("pump"))
    root.add_child(pump_button)

    var interact_button := Button.new()
    interact_button.text = "VENDRE L'EAU"
    interact_button.position = Vector2(-285, -195)
    interact_button.anchor_left = 1.0
    interact_button.anchor_top = 1.0
    interact_button.anchor_right = 1.0
    interact_button.anchor_bottom = 1.0
    interact_button.size = Vector2(255, 66)
    interact_button.add_theme_font_size_override("font_size", 18)
    interact_button.pressed.connect(_interact)
    root.add_child(interact_button)

    _add_touch_button(root, "◀", Vector2(28, -112), "move_left")
    _add_touch_button(root, "▶", Vector2(154, -112), "move_right")
    _add_touch_button(root, "▲", Vector2(91, -174), "move_forward")
    _add_touch_button(root, "▼", Vector2(91, -50), "move_back")

func _add_touch_button(root: Control, label_text: String, offset: Vector2, action: String) -> void:
    var b := Button.new()
    b.text = label_text
    b.anchor_top = 1.0
    b.anchor_bottom = 1.0
    b.position = offset
    b.size = Vector2(58, 54)
    b.add_theme_font_size_override("font_size", 22)
    b.button_down.connect(func(): Input.action_press(action))
    b.button_up.connect(func(): Input.action_release(action))
    root.add_child(b)

func _shop_button(text_value: String, callback: Callable) -> void:
    var b := Button.new()
    b.text = text_value
    b.custom_minimum_size = Vector2(245, 42)
    b.add_theme_font_size_override("font_size", 14)
    b.pressed.connect(callback)
    shop_panel.add_child(b)

func _interact() -> void:
    if carried <= 0.0:
        hint_label.text = "Pompe au bord de l'eau, puis reviens vendre ta récolte."
        return
    var distance := player.global_position.distance_to(Vector3(7, 0, 17))
    if distance > 9.0:
        hint_label.text = "Approche-toi de la cuve blanche pour vendre ton eau."
        return
    var earned := carried * 0.35
    money += earned
    total_removed = min(total_removed + carried, LAKE_TARGET)
    carried = 0.0
    hint_label.text = "Récolte vendue : +%.1f $" % earned

func _upgrade_pump() -> void:
    var cost := 40.0 + pump_level * 35.0
    if money < cost:
        hint_label.text = "Il te faut %.0f $ pour améliorer la pompe." % cost
        return
    money -= cost
    pump_level += 1
    pump_rate *= 1.85
    hint_label.text = "Débit amélioré ! La pompe est %.1fx plus rapide." % pump_rate

func _upgrade_capacity() -> void:
    var cost := 60.0 + (capacity - 18.0) * 2.0
    if money < cost:
        hint_label.text = "Il te faut %.0f $ pour agrandir le réservoir." % cost
        return
    money -= cost
    capacity += 18.0
    hint_label.text = "Capacité du réservoir : %.0f L." % capacity

func _buy_auto_pump() -> void:
    var cost := 250.0 * pow(2.0, auto_pumps)
    if money < cost:
        hint_label.text = "Il te faut %.0f $ pour installer une pompe automatique." % cost
        return
    money -= cost
    auto_pumps += 1
    auto_rate += 4.0 + pump_level
    hint_label.text = "Pompe automatique installée : %.1f L/s." % (auto_rate * auto_pumps)

func _update_water() -> void:
    var progress: float = clampf(total_removed / LAKE_TARGET, 0.0, 1.0)
    water_mesh.position.y = 0.48 - progress * 0.42
    water_mesh.scale.y = max(0.08, 1.0 - progress * 0.72)

func _refresh_hud() -> void:
    if stats_label == null:
        return
    stats_label.text = "Argent : %.1f $    |    Réservoir : %.1f / %.0f L\nEau retirée : %.1f L    |    Pompes auto : %d" % [money, carried, capacity, total_removed, auto_pumps]
    progress_bar.value = total_removed
    if player.global_position.distance_to(Vector3(0, 0, 18)) < 14.0:
        hint_label.text = "Maintiens POMPER (R1 / Espace) pour remplir ton réservoir."
    elif player.global_position.distance_to(Vector3(7, 0, 17)) < 9.0:
        hint_label.text = "Appuie sur VENDRE (Croix / E) pour gagner de l'argent."
    elif total_removed >= LAKE_TARGET:
        hint_label.text = "BRAVO ! Le lac est vide. Tu as terminé le premier objectif !"
    else:
        hint_label.text = "Explore la berge, pompe de l'eau et développe ton installation."
