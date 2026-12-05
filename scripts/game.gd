extends Node3D

const PLAYER_SCRIPT = preload("res://scripts/player.gd")
const LAKE_TARGET := 180000.0
const LAKE_CENTER := Vector3(0, -0.5, 0)
const PUMP_SPOT := Vector3(0, -0.9, 16.0)
const SELL_SPOT := Vector3(10.0, -0.9, 25.0)

var player: LakePlayer
var water_mesh: MeshInstance3D
var money := 0.0
var total_removed := 0.0
var carried := 0.0
var capacity := 12.0
var pump_rate := 0.65
var pump_level := 0
var tank_level := 0
var speed_level := 0
var auto_pumps := 0
var auto_rate := 0.0
var prestige := 0
var pumping := false
var hud: CanvasLayer
var stats_label: Label
var hint_label: Label
var progress_bar: ProgressBar
var pump_button: Button
var shop_panel: VBoxContainer
var discovery_label: Label
var discovery_nodes: Array[Node3D] = []
var discovered: Array[bool] = [false, false, false, false, false]
var time_passed := 0.0

func _ready() -> void:
    _setup_input()
    _build_world()
    _spawn_player()
    _build_hud()
    _refresh_hud()

func _process(delta: float) -> void:
    time_passed += delta
    var near_water := player.global_position.distance_to(PUMP_SPOT) < 7.5
    var near_sell := player.global_position.distance_to(SELL_SPOT) < 7.0
    pumping = Input.is_action_pressed("pump")
    if Input.is_action_just_pressed("interact"):
        _interact()
    if near_water and pumping and total_removed < LAKE_TARGET and carried < capacity:
        var amount := minf(pump_rate * _production_multiplier() * delta, capacity - carried)
        amount = minf(amount, LAKE_TARGET - total_removed)
        carried += amount
        total_removed += amount
    if auto_pumps > 0 and total_removed < LAKE_TARGET:
        var automated := minf(auto_rate * _production_multiplier() * delta, LAKE_TARGET - total_removed)
        total_removed += automated
        money += automated * _sale_price()
    _update_water(delta)
    _check_discoveries()
    if near_water and carried >= capacity - 0.01:
        hint_label.text = "Réservoir plein ! Rejoins le dépôt pour vendre ta récolte."
    elif near_water and pumping:
        hint_label.text = "Extraction en cours… %.1f L/s" % (pump_rate * _production_multiplier())
    elif near_water:
        hint_label.text = "Maintiens POMPER pour extraire l'eau du lac."
    elif near_sell and carried > 0.0:
        hint_label.text = "Appuie sur VENDRE pour encaisser %.1f $." % (carried * _sale_price())
    elif total_removed >= LAKE_TARGET:
        hint_label.text = "Le bassin est vide ! Tu peux lancer un nouveau contrat."
    _refresh_hud()

func _setup_input() -> void:
    _add_key_action("move_left", KEY_A, KEY_LEFT)
    _add_key_action("move_right", KEY_D, KEY_RIGHT)
    _add_key_action("move_forward", KEY_W, KEY_UP)
    _add_key_action("move_back", KEY_S, KEY_DOWN)
    _add_key_action("pump", KEY_SPACE)
    _add_key_action("interact", KEY_E, KEY_ENTER)
    _add_key_action("sprint", KEY_SHIFT)
    _add_key_action("jump", KEY_SPACE)
    _add_pad_button("move_left", JOY_BUTTON_DPAD_LEFT)
    _add_pad_button("move_right", JOY_BUTTON_DPAD_RIGHT)
    _add_pad_button("move_forward", JOY_BUTTON_DPAD_UP)
    _add_pad_button("move_back", JOY_BUTTON_DPAD_DOWN)
    _add_pad_button("pump", JOY_BUTTON_RIGHT_SHOULDER)
    _add_pad_axis("pump", JOY_AXIS_TRIGGER_RIGHT, 1.0)
    _add_pad_button("interact", JOY_BUTTON_A)
    _add_pad_button("sprint", JOY_BUTTON_LEFT_STICK)
    _add_pad_button("jump", JOY_BUTTON_B)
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

func _material(color: Color, roughness := 0.86, metallic := 0.0) -> StandardMaterial3D:
    var mat := StandardMaterial3D.new()
    mat.albedo_color = color
    mat.roughness = roughness
    mat.metallic = metallic
    return mat

func _box(parent: Node3D, size: Vector3, pos: Vector3, color: Color, node_name := "Prop") -> MeshInstance3D:
    var node := MeshInstance3D.new()
    node.name = node_name
    var mesh := BoxMesh.new()
    mesh.size = size
    node.mesh = mesh
    node.position = pos
    node.material_override = _material(color)
    parent.add_child(node)
    return node

func _sphere(parent: Node3D, radius: float, pos: Vector3, color: Color, scale_value := Vector3.ONE) -> MeshInstance3D:
    var node := MeshInstance3D.new()
    var mesh := SphereMesh.new()
    mesh.radius = radius
    mesh.height = radius * 2.0
    node.mesh = mesh
    node.position = pos
    node.scale = scale_value
    node.material_override = _material(color)
    parent.add_child(node)
    return node

func _cylinder(parent: Node3D, radius: float, height: float, pos: Vector3, color: Color) -> MeshInstance3D:
    var node := MeshInstance3D.new()
    var mesh := CylinderMesh.new()
    mesh.top_radius = radius
    mesh.bottom_radius = radius
    mesh.height = height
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
    var sky_mat := ProceduralSkyMaterial.new()
    sky_mat.sky_top_color = Color(0.10, 0.25, 0.40)
    sky_mat.sky_horizon_color = Color(0.72, 0.83, 0.86)
    sky_mat.ground_bottom_color = Color(0.15, 0.22, 0.18)
    sky_mat.ground_horizon_color = Color(0.52, 0.63, 0.52)
    sky_mat.sun_angle_max = 18.0
    env.sky.sky_material = sky_mat
    env.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
    env.ambient_light_energy = 0.85
    env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
    env.tonemap_exposure = 1.08
    env.fog_enabled = true
    env.fog_light_color = Color(0.69, 0.79, 0.78)
    env.fog_density = 0.0018
    env.glow_enabled = true
    env.glow_intensity = 0.32
    world_env.environment = env
    add_child(world_env)

    var sun := DirectionalLight3D.new()
    sun.rotation_degrees = Vector3(-48, -32, 0)
    sun.light_energy = 1.25
    sun.shadow_enabled = true
    sun.directional_shadow_max_distance = 90.0
    add_child(sun)

    _box(self, Vector3(150, 0.7, 150), Vector3(0, -1.35, 0), Color(0.22, 0.34, 0.23), "IslandGround")
    var ground_body := StaticBody3D.new()
    ground_body.position = Vector3(0, -1.35, 0)
    var ground_collision := CollisionShape3D.new()
    var ground_shape := BoxShape3D.new()
    ground_shape.size = Vector3(150, 0.7, 150)
    ground_collision.shape = ground_shape
    ground_body.add_child(ground_collision)
    add_child(ground_body)

    _box(self, Vector3(49, 0.6, 37), Vector3(0, -2.55, 0), Color(0.48, 0.39, 0.25), "LakeBasin")
    _box(self, Vector3(47, 0.12, 35), Vector3(0, -2.18, 0), Color(0.58, 0.49, 0.32), "SandyLakeBed")
    _create_water()

    for i in range(34):
        var angle := TAU * float(i) / 34.0
        var x := cos(angle) * 27.0
        var z := sin(angle) * 21.0
        var rock_color := Color(0.37, 0.40, 0.35) if i % 3 == 0 else Color(0.48, 0.45, 0.36)
        _sphere(self, 1.0 + float(i % 4) * 0.25, Vector3(x, -0.56, z), rock_color, Vector3(1.5, 0.48, 1.0))

    _build_dock()
    _build_pump_station()
    _build_selling_depot()
    _build_trees()
    _build_reeds()
    _build_discoveries()
    _build_hills()

func _create_water() -> void:
    water_mesh = MeshInstance3D.new()
    water_mesh.name = "AnimatedLakeSurface"
    var plane := PlaneMesh.new()
    plane.size = Vector2(46, 34)
    plane.subdivide_width = 60
    plane.subdivide_depth = 48
    water_mesh.mesh = plane
    water_mesh.position = Vector3(0, -0.55, 0)
    var shader := Shader.new()
    shader.code = """
shader_type spatial;
render_mode blend_mix, depth_draw_opaque, cull_back;
uniform vec4 deep_color : source_color = vec4(0.015, 0.20, 0.31, 1.0);
uniform vec4 shallow_color : source_color = vec4(0.10, 0.55, 0.65, 1.0);
uniform float wave_strength = 0.045;
void vertex() {
    float wave_a = sin(VERTEX.x * 0.42 + TIME * 1.15);
    float wave_b = cos(VERTEX.z * 0.55 - TIME * 0.86);
    VERTEX.y += (wave_a + wave_b) * wave_strength;
}
void fragment() {
    float bands = sin(UV.x * 55.0 + TIME * 0.8) * 0.035;
    vec3 water_color = mix(deep_color.rgb, shallow_color.rgb, clamp(UV.y + bands, 0.0, 1.0));
    ALBEDO = water_color;
    METALLIC = 0.16;
    ROUGHNESS = 0.19;
    ALPHA = 0.88;
}
"""
    var water_material := ShaderMaterial.new()
    water_material.shader = shader
    water_mesh.material_override = water_material
    add_child(water_mesh)

func _build_dock() -> void:
    for i in range(9):
        _box(self, Vector3(4.4, 0.18, 0.65), Vector3(0, -0.62, 18.0 + float(i) * 0.68), Color(0.42, 0.27, 0.15), "DockPlank")
    for x in [-2.0, 2.0]:
        for z in [18.2, 23.2]:
            _cylinder(self, 0.22, 2.0, Vector3(x, -1.25, z), Color(0.25, 0.17, 0.11))

func _build_pump_station() -> void:
    _box(self, Vector3(4.5, 2.7, 3.8), Vector3(-8.0, 0.35, 19.0), Color(0.74, 0.78, 0.74), "PumpHouse")
    _box(self, Vector3(5.0, 0.35, 4.2), Vector3(-8.0, 1.9, 19.0), Color(0.27, 0.34, 0.34), "PumpRoof")
    _cylinder(self, 0.72, 1.25, Vector3(-8.0, -0.55, 15.9), Color(0.18, 0.42, 0.48))
    _cylinder(self, 0.13, 2.2, Vector3(-8.0, 0.12, 15.9), Color(0.65, 0.72, 0.69))
    _box(self, Vector3(0.18, 0.2, 2.0), Vector3(-8.0, 0.7, 14.8), Color(0.85, 0.69, 0.28), "PumpPipe")
    _box(self, Vector3(2.2, 0.16, 1.2), Vector3(0, -0.63, 16.0), Color(0.33, 0.25, 0.16), "PumpPlatform")

func _build_selling_depot() -> void:
    _box(self, Vector3(5.0, 3.2, 4.4), Vector3(10.0, 0.0, 26.0), Color(0.72, 0.76, 0.75), "WaterDepot")
    _box(self, Vector3(5.5, 0.35, 4.8), Vector3(10.0, 1.8, 26.0), Color(0.22, 0.31, 0.35), "DepotRoof")
    _cylinder(self, 1.35, 3.2, Vector3(10.0, -0.3, 22.8), Color(0.66, 0.78, 0.78))
    _cylinder(self, 1.42, 0.18, Vector3(10.0, 1.34, 22.8), Color(0.25, 0.39, 0.43))
    _box(self, Vector3(2.2, 0.16, 1.4), Vector3(10.0, -0.63, 20.0), Color(0.9, 0.68, 0.22), "SaleMarker")

func _build_trees() -> void:
    for i in range(46):
        var angle := TAU * float(i) / 46.0
        var radius := 43.0 + float(i % 5) * 2.0
        var x := cos(angle) * radius
        var z := sin(angle) * (34.0 + float(i % 4) * 1.8)
        var height := 2.8 + float(i % 4) * 0.35
        _cylinder(self, 0.22, height, Vector3(x, -0.9 + height * 0.5, z), Color(0.28, 0.19, 0.12))
        _sphere(self, 1.8 + float(i % 3) * 0.2, Vector3(x, height + 0.2, z), Color(0.13, 0.31 + float(i % 4) * 0.025, 0.19), Vector3(1.0, 1.25, 1.0))
        _sphere(self, 1.25, Vector3(x + 0.7, height + 0.6, z - 0.4), Color(0.18, 0.39, 0.22), Vector3(1.0, 1.1, 1.0))

func _build_reeds() -> void:
    for i in range(44):
        var angle := TAU * float(i) / 44.0
        var x := cos(angle) * 25.0
        var z := sin(angle) * 19.0
        for j in range(3):
            var offset := float(j) * 0.22
            var reed := _cylinder(self, 0.045, 1.0 + float(j % 2) * 0.25, Vector3(x + offset, -0.18, z - offset), Color(0.28, 0.39, 0.16))
            reed.rotation.z = 0.08 * float(j - 1)

func _build_hills() -> void:
    for i in range(12):
        var x := -65.0 + float(i) * 12.0
        var hill := _sphere(self, 8.0 + float(i % 3), Vector3(x, -0.4, -52.0 - float(i % 2) * 8.0), Color(0.24, 0.36, 0.27), Vector3(1.8, 0.8, 1.1))
        hill.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF

func _build_discoveries() -> void:
    var boat := Node3D.new()
    boat.name = "OldRowboatDiscovery"
    _box(boat, Vector3(5.0, 0.35, 1.3), Vector3(0, 0, 0), Color(0.32, 0.19, 0.10), "BoatHull")
    _box(boat, Vector3(3.2, 0.12, 0.18), Vector3(0, 0.35, 0), Color(0.49, 0.33, 0.18), "BoatSeat")
    boat.position = Vector3(-12, -1.85, -5)
    add_child(boat)
    discovery_nodes.append(boat)

    var pipe := Node3D.new()
    _cylinder(pipe, 0.32, 3.2, Vector3(0, 0, 0), Color(0.43, 0.48, 0.43))
    _box(pipe, Vector3(2.8, 0.22, 0.22), Vector3(0, 1.2, 0), Color(0.62, 0.52, 0.32))
    pipe.position = Vector3(13, -1.9, -7)
    add_child(pipe)
    discovery_nodes.append(pipe)

    var cave := Node3D.new()
    _sphere(cave, 3.5, Vector3(0, 0, 0), Color(0.28, 0.31, 0.28), Vector3(1.5, 0.55, 1.0))
    _sphere(cave, 1.1, Vector3(0, 0.7, 0), Color(0.08, 0.16, 0.16), Vector3(1.4, 0.7, 0.9))
    cave.position = Vector3(-3, -2.0, -11)
    add_child(cave)
    discovery_nodes.append(cave)

    var spring := Node3D.new()
    _cylinder(spring, 1.6, 0.3, Vector3(0, 0, 0), Color(0.42, 0.58, 0.54))
    _cylinder(spring, 0.95, 0.12, Vector3(0, 0.2, 0), Color(0.17, 0.55, 0.68))
    spring.position = Vector3(7, -2.05, 8)
    add_child(spring)
    discovery_nodes.append(spring)

    var machine := Node3D.new()
    _box(machine, Vector3(3.2, 2.1, 2.0), Vector3(0, 0, 0), Color(0.31, 0.39, 0.38))
    _cylinder(machine, 0.72, 0.3, Vector3(0, 1.2, 0), Color(0.83, 0.62, 0.22))
    machine.position = Vector3(17, -2.0, 2)
    add_child(machine)
    discovery_nodes.append(machine)

    for node in discovery_nodes:
        node.visible = false

func _spawn_player() -> void:
    player = PLAYER_SCRIPT.new()
    player.name = "Player"
    player.position = Vector3(0, -0.98, 29)
    add_child(player)

func _build_hud() -> void:
    hud = CanvasLayer.new()
    hud.layer = 5
    add_child(hud)
    var root := Control.new()
    root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
    hud.add_child(root)

    var title := _label("EMPTY THE LAKE", 27, Color(0.96, 0.98, 0.97))
    title.position = Vector2(26, 18)
    root.add_child(title)

    stats_label = _label("", 16, Color(0.92, 0.96, 0.94))
    stats_label.position = Vector2(28, 58)
    stats_label.custom_minimum_size = Vector2(370, 58)
    root.add_child(stats_label)

    progress_bar = ProgressBar.new()
    progress_bar.position = Vector2(28, 126)
    progress_bar.size = Vector2(340, 16)
    progress_bar.max_value = LAKE_TARGET
    progress_bar.show_percentage = false
    root.add_child(progress_bar)

    hint_label = _label("Explore le bord du lac.", 14, Color(1.0, 0.88, 0.58))
    hint_label.position = Vector2(28, 151)
    hint_label.custom_minimum_size = Vector2(450, 42)
    root.add_child(hint_label)

    discovery_label = _label("", 15, Color(0.68, 0.92, 0.85))
    discovery_label.position = Vector2(28, 195)
    root.add_child(discovery_label)

    var panel := PanelContainer.new()
    panel.position = Vector2(-292, 20)
    panel.anchor_left = 1.0
    panel.anchor_right = 1.0
    panel.size = Vector2(272, 380)
    var panel_style := StyleBoxFlat.new()
    panel_style.bg_color = Color(0.035, 0.09, 0.11, 0.88)
    panel_style.border_color = Color(0.35, 0.62, 0.59, 0.75)
    panel_style.set_border_width_all(1)
    panel_style.set_corner_radius_all(14)
    panel_style.content_margin_left = 12
    panel_style.content_margin_right = 12
    panel_style.content_margin_top = 12
    panel_style.content_margin_bottom = 12
    panel.add_theme_stylebox_override("panel", panel_style)
    root.add_child(panel)

    var shop_content := VBoxContainer.new()
    shop_content.add_theme_constant_override("separation", 7)
    panel.add_child(shop_content)
    var shop_title := _label("ATELIER", 19, Color(0.96, 0.78, 0.36))
    shop_content.add_child(shop_title)
    shop_panel = shop_content
    _shop_button("Pompe plus puissante", _upgrade_pump)
    _shop_button("Réservoir plus grand", _upgrade_capacity)
    _shop_button("Bottes de terrain", _upgrade_speed)
    _shop_button("Pompe automatique", _buy_auto_pump)
    _shop_button("Nouveau contrat (prestige)", _start_new_contract)

    pump_button = _make_action_button(root, "MAINTENIR : POMPER", Vector2(-300, -98), Vector2(270, 68))
    pump_button.button_down.connect(func(): Input.action_press("pump"))
    pump_button.button_up.connect(func(): Input.action_release("pump"))
    var sell_button := _make_action_button(root, "VENDRE L'EAU", Vector2(-300, -178), Vector2(270, 62))
    sell_button.pressed.connect(_interact)

    _add_touch_button(root, "◀", Vector2(28, -116), "move_left")
    _add_touch_button(root, "▶", Vector2(150, -116), "move_right")
    _add_touch_button(root, "▲", Vector2(89, -176), "move_forward")
    _add_touch_button(root, "▼", Vector2(89, -56), "move_back")

func _label(text_value: String, font_size: int, color: Color) -> Label:
    var label := Label.new()
    label.text = text_value
    label.add_theme_font_size_override("font_size", font_size)
    label.add_theme_color_override("font_color", color)
    label.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.65))
    label.add_theme_constant_override("shadow_offset_x", 1)
    label.add_theme_constant_override("shadow_offset_y", 2)
    return label

func _make_action_button(root: Control, text_value: String, offset: Vector2, button_size: Vector2) -> Button:
    var button := Button.new()
    button.text = text_value
    button.anchor_left = 1.0
    button.anchor_top = 1.0
    button.anchor_right = 1.0
    button.anchor_bottom = 1.0
    button.position = offset
    button.size = button_size
    button.add_theme_font_size_override("font_size", 17)
    root.add_child(button)
    return button

func _add_touch_button(root: Control, label_text: String, offset: Vector2, action: String) -> void:
    var button := Button.new()
    button.text = label_text
    button.anchor_top = 1.0
    button.anchor_bottom = 1.0
    button.position = offset
    button.size = Vector2(56, 52)
    button.add_theme_font_size_override("font_size", 21)
    button.button_down.connect(func(): Input.action_press(action))
    button.button_up.connect(func(): Input.action_release(action))
    root.add_child(button)

func _shop_button(base_text: String, callback: Callable) -> void:
    var button := Button.new()
    button.text = base_text
    button.custom_minimum_size = Vector2(240, 42)
    button.add_theme_font_size_override("font_size", 13)
    button.pressed.connect(callback)
    shop_panel.add_child(button)

func _interact() -> void:
    if carried <= 0.0:
        hint_label.text = "Tu n'as pas encore d'eau à vendre."
        return
    if player.global_position.distance_to(SELL_SPOT) > 7.0:
        hint_label.text = "Rejoins le dépôt près du grand réservoir pour vendre ton eau."
        return
    var earned := carried * _sale_price()
    money += earned
    hint_label.text = "Livraison validée : +%.1f $." % earned
    carried = 0.0

func _upgrade_pump() -> void:
    var cost := 35.0 * pow(1.72, pump_level)
    if not _pay(cost):
        return
    pump_level += 1
    pump_rate *= 1.48
    hint_label.text = "Pompe améliorée : débit de base %.2f L/s." % pump_rate

func _upgrade_capacity() -> void:
    var cost := 55.0 * pow(1.68, tank_level)
    if not _pay(cost):
        return
    tank_level += 1
    capacity *= 1.42
    hint_label.text = "Réservoir agrandi : %.0f L." % capacity

func _upgrade_speed() -> void:
    var cost := 90.0 * pow(1.82, speed_level)
    if not _pay(cost):
        return
    speed_level += 1
    player.move_speed += 0.8
    hint_label.text = "Équipement amélioré : déplacements plus rapides."

func _buy_auto_pump() -> void:
    var cost := 280.0 * pow(2.05, auto_pumps)
    if not _pay(cost):
        return
    auto_pumps += 1
    auto_rate += 0.75 * pow(1.65, auto_pumps - 1)
    hint_label.text = "Pompe automatique installée : %.2f L/s." % auto_rate

func _pay(cost: float) -> bool:
    if money < cost:
        hint_label.text = "Il te faut %.0f $ pour cet achat." % cost
        return false
    money -= cost
    return true

func _production_multiplier() -> float:
    var bonus := 1.0 + float(prestige) * 0.65
    var progress := total_removed / LAKE_TARGET
    if progress >= 0.85:
        bonus *= 3.0
    elif progress >= 0.60:
        bonus *= 2.0
    elif progress >= 0.30:
        bonus *= 1.45
    return bonus

func _sale_price() -> float:
    return 0.35 * (1.0 + float(prestige) * 0.2)

func _update_water(delta: float) -> void:
    var progress := clampf(total_removed / LAKE_TARGET, 0.0, 1.0)
    var target_y := -0.55 - progress * 1.48
    water_mesh.position.y = lerpf(water_mesh.position.y, target_y, minf(delta * 2.2, 1.0))
    water_mesh.visible = progress < 0.999
    water_mesh.scale = Vector3.ONE * (1.0 - progress * 0.035)

func _check_discoveries() -> void:
    var progress := total_removed / LAKE_TARGET
    var thresholds := [0.10, 0.28, 0.48, 0.70, 0.90]
    var names := ["Une vieille barque apparaît", "Une ancienne conduite est dégagée", "Une cavité naturelle est révélée", "Une source minérale est découverte", "Une ancienne machine de pompage refait surface"]
    for i in range(thresholds.size()):
        if progress >= thresholds[i] and not discovered[i]:
            discovered[i] = true
            discovery_nodes[i].visible = true
            var reward := 100.0 * pow(2.0, i)
            money += reward
            discovery_label.text = "DÉCOUVERTE : " + names[i] + "  (+%.0f $)" % reward
            hint_label.text = "Découverte ! Explore la zone révélée pour voir ce qui a émergé."

func _start_new_contract() -> void:
    if total_removed < LAKE_TARGET:
        hint_label.text = "Termine le drainage du bassin avant de lancer un nouveau contrat."
        return
    prestige += 1
    money = 0.0
    total_removed = 0.0
    carried = 0.0
    capacity = 12.0
    pump_rate = 0.65
    pump_level = 0
    tank_level = 0
    speed_level = 0
    auto_pumps = 0
    auto_rate = 0.0
    player.move_speed = 5.2
    discovered = [false, false, false, false, false]
    for node in discovery_nodes:
        node.visible = false
    discovery_label.text = "CONTRAT " + str(prestige + 1) + " : multiplicateur permanent x%.2f" % (1.0 + float(prestige) * 0.65)
    hint_label.text = "Nouveau bassin ! Ton expérience permanente accélère la suite."

func _refresh_hud() -> void:
    if stats_label == null:
        return
    var progress := total_removed / LAKE_TARGET * 100.0
    stats_label.text = "ARGENT  %.1f $     EAU  %.1f / %.0f L\nDRAINÉ  %.1f %%     AUTOMATISATION  %d" % [money, carried, capacity, progress, auto_pumps]
    progress_bar.value = total_removed
    var mult := _production_multiplier()
    if pump_button != null:
        pump_button.text = "MAINTENIR : POMPER  (%.1f L/s)" % (pump_rate * mult)
