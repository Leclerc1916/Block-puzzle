extends Node3D

const PLAYER_SCRIPT = preload("res://scripts/player.gd")
const LAKE_TARGET := 180000.0
const PUMP_SPOT := Vector3(-1.5, -0.8, 15.0)
const SELL_SPOT := Vector3(10.0, -0.9, 26.0)
const WORKSHOP_SPOT := Vector3(-16.0, -0.9, 23.0)
const WORLD_LIMIT := 118.0

var player: LakePlayer
var water_mesh: MeshInstance3D
var money := 0.0
var total_removed := 0.0
var carried := 0.0
var capacity := 18.0
var pump_rate := 0.8
var pump_level := 0
var tank_level := 0
var speed_level := 0
var auto_pumps := 0
var auto_rate := 0.0
var prestige := 0
var pumping := false
var time_passed := 0.0
var hud: CanvasLayer
var stats_label: Label
var hint_label: Label
var progress_bar: ProgressBar
var pump_button: Button
var build_toggle_button: Button
var upgrade_toggle_button: Button
var sell_button: Button
var upgrade_panel: PanelContainer
var build_panel: PanelContainer
var build_hint: Label
var discovery_label: Label
var discovery_nodes: Array[Node3D] = []
var discovered: Array[bool] = [false, false, false, false, false]
var built_count := 0
var built_objects: Array[Node3D] = []

func _ready() -> void:
    _setup_input()
    _build_world()
    _spawn_player()
    _build_hud()
    _refresh_hud()

func _process(delta: float) -> void:
    time_passed += delta
    var near_water := player.global_position.distance_to(PUMP_SPOT) < 4.8
    var near_sell := player.global_position.distance_to(SELL_SPOT) < 5.5
    var near_workshop := player.global_position.distance_to(WORKSHOP_SPOT) < 6.0
    pumping = Input.is_action_pressed("pump")
    if Input.is_action_just_pressed("interact"):
        if near_workshop:
            _toggle_build_menu()
        elif near_sell:
            _sell_water()
    if Input.is_action_just_pressed("upgrade_menu"):
        _toggle_upgrade_menu()
    if Input.is_action_just_pressed("build_menu") and near_workshop:
        _toggle_build_menu()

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
        hint_label.text = "Réservoir plein. Va vendre l'eau au dépôt."
    elif near_water and pumping:
        hint_label.text = "Pompage en cours — %.1f L/s" % (pump_rate * _production_multiplier())
    elif near_water:
        hint_label.text = "Maintiens le bouton POMPER pour extraire l'eau."
    elif near_sell and carried > 0.0:
        hint_label.text = "Dépôt : appuie sur VENDRE pour encaisser ta cargaison."
    elif near_workshop:
        hint_label.text = "ATELIER — appuie sur CONSTRUIRE pour aménager ton site."
    elif total_removed >= LAKE_TARGET:
        hint_label.text = "Bassin vidé ! Retourne au bureau pour lancer un nouveau contrat."
    if build_hint:
        build_hint.visible = near_workshop
    if build_toggle_button:
        build_toggle_button.visible = near_workshop
    if sell_button:
        sell_button.visible = near_sell
    if pump_button:
        pump_button.visible = near_water
    _refresh_hud()

func _setup_input() -> void:
    _key_action("move_left", KEY_A, KEY_LEFT)
    _key_action("move_right", KEY_D, KEY_RIGHT)
    _key_action("move_forward", KEY_W, KEY_UP)
    _key_action("move_back", KEY_S, KEY_DOWN)
    _key_action("pump", KEY_SPACE)
    _key_action("interact", KEY_E, KEY_ENTER)
    _key_action("sprint", KEY_SHIFT)
    _key_action("upgrade_menu", KEY_U)
    _key_action("build_menu", KEY_B)
    _pad_button("move_left", JOY_BUTTON_DPAD_LEFT)
    _pad_button("move_right", JOY_BUTTON_DPAD_RIGHT)
    _pad_button("move_forward", JOY_BUTTON_DPAD_UP)
    _pad_button("move_back", JOY_BUTTON_DPAD_DOWN)
    _pad_button("pump", JOY_BUTTON_RIGHT_SHOULDER)
    _pad_axis("pump", JOY_AXIS_TRIGGER_RIGHT, 1.0)
    _pad_button("interact", JOY_BUTTON_A)
    _pad_button("sprint", JOY_BUTTON_LEFT_STICK)
    _pad_button("upgrade_menu", JOY_BUTTON_Y)
    _pad_button("build_menu", JOY_BUTTON_X)
    _pad_axis("move_left", JOY_AXIS_LEFT_X, -1.0)
    _pad_axis("move_right", JOY_AXIS_LEFT_X, 1.0)
    _pad_axis("move_forward", JOY_AXIS_LEFT_Y, -1.0)
    _pad_axis("move_back", JOY_AXIS_LEFT_Y, 1.0)

func _key_action(action: String, key: Key, alternate: Key = KEY_NONE) -> void:
    if not InputMap.has_action(action):
        InputMap.add_action(action)
    var event := InputEventKey.new()
    event.physical_keycode = key
    InputMap.action_add_event(action, event)
    if alternate != KEY_NONE:
        var second := InputEventKey.new()
        second.physical_keycode = alternate
        InputMap.action_add_event(action, second)

func _pad_button(action: String, button: JoyButton) -> void:
    var event := InputEventJoypadButton.new()
    event.button_index = button
    InputMap.action_add_event(action, event)

func _pad_axis(action: String, axis: JoyAxis, value: float) -> void:
    var event := InputEventJoypadMotion.new()
    event.axis = axis
    event.axis_value = value
    InputMap.action_add_event(action, event)

func _mat(color: Color, roughness := 0.84, metallic := 0.0) -> StandardMaterial3D:
    var material := StandardMaterial3D.new()
    material.albedo_color = color
    material.roughness = roughness
    material.metallic = metallic
    return material

func _box(parent: Node3D, size: Vector3, pos: Vector3, color: Color, node_name := "Prop", roughness := 0.84) -> MeshInstance3D:
    var node := MeshInstance3D.new()
    node.name = node_name
    var mesh := BoxMesh.new()
    mesh.size = size
    node.mesh = mesh
    node.position = pos
    node.material_override = _mat(color, roughness)
    parent.add_child(node)
    return node

func _sphere(parent: Node3D, radius: float, pos: Vector3, color: Color, scale_value := Vector3.ONE, roughness := 0.9) -> MeshInstance3D:
    var node := MeshInstance3D.new()
    var mesh := SphereMesh.new()
    mesh.radius = radius
    mesh.height = radius * 2.0
    node.mesh = mesh
    node.position = pos
    node.scale = scale_value
    node.material_override = _mat(color, roughness)
    parent.add_child(node)
    return node

func _cylinder(parent: Node3D, radius: float, height: float, pos: Vector3, color: Color, roughness := 0.78) -> MeshInstance3D:
    var node := MeshInstance3D.new()
    var mesh := CylinderMesh.new()
    mesh.top_radius = radius
    mesh.bottom_radius = radius
    mesh.height = height
    node.mesh = mesh
    node.position = pos
    node.material_override = _mat(color, roughness)
    parent.add_child(node)
    return node

func _build_world() -> void:
    var world_env := WorldEnvironment.new()
    var env := Environment.new()
    env.background_mode = Environment.BG_SKY
    env.sky = Sky.new()
    var sky_mat := ProceduralSkyMaterial.new()
    sky_mat.sky_top_color = Color(0.13, 0.25, 0.37)
    sky_mat.sky_horizon_color = Color(0.72, 0.78, 0.74)
    sky_mat.ground_bottom_color = Color(0.12, 0.16, 0.12)
    sky_mat.ground_horizon_color = Color(0.43, 0.49, 0.40)
    sky_mat.sun_angle_max = 24.0
    env.sky.sky_material = sky_mat
    env.ambient_light_source = Environment.AMBIENT_SOURCE_SKY
    env.ambient_light_energy = 0.72
    env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
    env.tonemap_exposure = 1.0
    env.fog_enabled = true
    env.fog_light_color = Color(0.58, 0.67, 0.64)
    env.fog_density = 0.0026
    env.glow_enabled = false
    env.ssr_enabled = false
    env.ssil_enabled = false
    world_env.environment = env
    add_child(world_env)

    var sun := DirectionalLight3D.new()
    sun.rotation_degrees = Vector3(-42, -28, 0)
    sun.light_energy = 1.05
    sun.shadow_enabled = true
    sun.directional_shadow_max_distance = 55.0
    sun.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
    sun.directional_shadow_blend_splits = true
    add_child(sun)

    _make_ground()
    _make_lake_basin()
    _create_water()
    _build_dock()
    _build_pump_station()
    _build_selling_depot()
    _build_workshop()
    _build_forests()
    _build_reeds()
    _build_rocks()
    _build_distant_ridges()
    _build_world_barriers()
    _build_discoveries()

func _make_ground() -> void:
    var ground := MeshInstance3D.new()
    var plane := PlaneMesh.new()
    plane.size = Vector2(260, 260)
    plane.subdivide_width = 32
    plane.subdivide_depth = 32
    ground.mesh = plane
    ground.position.y = -1.38
    var ground_shader := Shader.new()
    ground_shader.code = """
shader_type spatial;
varying vec3 world_pos;
float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float value_noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
void vertex() {
    world_pos = (MODEL_MATRIX * vec4(VERTEX, 1.0)).xyz;
}
void fragment() {
    vec2 p = world_pos.xz * 0.22;
    float n = value_noise(p) * 0.55 + value_noise(p * 2.7) * 0.28 + value_noise(p * 7.0) * 0.17;
    vec3 grass_dark = vec3(0.105, 0.16, 0.095);
    vec3 grass_light = vec3(0.28, 0.32, 0.19);
    vec3 soil = vec3(0.25, 0.22, 0.16);
    vec3 grass = mix(grass_dark, grass_light, smoothstep(0.2, 0.82, n));
    float patches = smoothstep(0.61, 0.82, value_noise(p * 0.42 + 7.1));
    ALBEDO = mix(grass, soil, patches * 0.28);
    ROUGHNESS = 0.98;
}
"""
    var ground_material := ShaderMaterial.new()
    ground_material.shader = ground_shader
    ground.material_override = ground_material
    add_child(ground)
    var body := StaticBody3D.new()
    body.position.y = -1.38
    var collision := CollisionShape3D.new()
    var shape := BoxShape3D.new()
    shape.size = Vector3(260, 1.0, 260)
    collision.shape = shape
    body.add_child(collision)
    add_child(body)

func _make_lake_basin() -> void:
    _box(self, Vector3(52, 0.7, 42), Vector3(0, -2.35, 0), Color(0.32, 0.30, 0.23), "LakeBed")
    _box(self, Vector3(49, 0.12, 39), Vector3(0, -1.96, 0), Color(0.46, 0.40, 0.29), "WetSand")
    var rock_mesh := SphereMesh.new()
    rock_mesh.radius = 1.0
    rock_mesh.height = 2.0
    var rock_mm := MultiMesh.new()
    rock_mm.mesh = rock_mesh
    rock_mm.transform_format = MultiMesh.TRANSFORM_3D
    rock_mm.instance_count = 50
    for i in range(50):
        var angle := TAU * float(i) / 50.0
        var x := cos(angle) * 26.0
        var z := sin(angle) * 21.0
        var scale_value := 0.85 + float(i % 4) * 0.25
        var basis := Basis(Vector3.UP, angle).scaled(Vector3(1.7 * scale_value, 0.55 * scale_value, scale_value))
        rock_mm.set_instance_transform(i, Transform3D(basis, Vector3(x, -0.65, z)))
    var rocks := MultiMeshInstance3D.new()
    rocks.multimesh = rock_mm
    rocks.material_override = _mat(Color(0.36, 0.38, 0.34), 1.0)
    rocks.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
    add_child(rocks)

func _create_water() -> void:
    water_mesh = MeshInstance3D.new()
    water_mesh.name = "LakeWater"
    var plane := PlaneMesh.new()
    plane.size = Vector2(47, 37)
    plane.subdivide_width = 24
    plane.subdivide_depth = 20
    water_mesh.mesh = plane
    water_mesh.position = Vector3(0, -0.48, 0)
    var shader := Shader.new()
    shader.code = """
shader_type spatial;
render_mode blend_mix, depth_draw_opaque, cull_back;
uniform vec4 deep_color : source_color = vec4(0.012, 0.105, 0.13, 1.0);
uniform vec4 shallow_color : source_color = vec4(0.13, 0.34, 0.31, 1.0);
uniform float wave_strength = 0.055;
void vertex() {
    float a = sin(VERTEX.x * 0.36 + TIME * 0.72);
    float b = cos(VERTEX.z * 0.48 - TIME * 0.54);
    VERTEX.y += (a + b) * wave_strength;
}
void fragment() {
    vec2 uv = UV * 5.0;
    float ripples = sin(uv.x * 12.0 + TIME * 0.7) * cos(uv.y * 10.0 - TIME * 0.55);
    vec3 col = mix(deep_color.rgb, shallow_color.rgb, clamp(UV.y * 0.7 + 0.2 + ripples * 0.045, 0.0, 1.0));
    ALBEDO = col;
    ROUGHNESS = 0.16;
    METALLIC = 0.22;
    SPECULAR = 0.8;
    ALPHA = 0.94;
}
"""
    var shader_material := ShaderMaterial.new()
    shader_material.shader = shader
    water_mesh.material_override = shader_material
    add_child(water_mesh)

func _build_dock() -> void:
    for i in range(12):
        _box(self, Vector3(4.5, 0.16, 0.52), Vector3(-1.5, -0.58, 16.0 + float(i) * 0.48), Color(0.31, 0.22, 0.14), "DockTimber")
    for x in [-3.5, 0.5]:
        for z in [16.4, 21.0]:
            _cylinder(self, 0.19, 2.1, Vector3(x, -1.25, z), Color(0.20, 0.15, 0.11))

func _build_pump_station() -> void:
    _box(self, Vector3(4.2, 2.7, 3.6), Vector3(-8.0, 0.15, 19.0), Color(0.43, 0.45, 0.40), "PumpShed")
    _box(self, Vector3(4.7, 0.32, 4.0), Vector3(-8.0, 1.65, 19.0), Color(0.20, 0.24, 0.23), "PumpShedRoof")
    _box(self, Vector3(1.1, 0.7, 0.12), Vector3(-8.0, 0.65, 17.15), Color(0.11, 0.17, 0.17), "ShedWindow", 0.25)
    _cylinder(self, 0.42, 1.1, Vector3(-1.5, -0.18, 14.5), Color(0.18, 0.31, 0.31), 0.32)
    _cylinder(self, 0.11, 1.9, Vector3(-1.5, 0.48, 14.5), Color(0.62, 0.64, 0.59), 0.3)
    _box(self, Vector3(0.75, 0.09, 0.12), Vector3(-1.5, 1.35, 14.5), Color(0.78, 0.58, 0.24), "PumpLever", 0.35)
    _cylinder(self, 0.08, 1.5, Vector3(-1.5, -0.2, 13.5), Color(0.11, 0.16, 0.16), 0.3)

func _build_selling_depot() -> void:
    _box(self, Vector3(5.2, 3.1, 4.4), Vector3(10.0, 0.0, 26.0), Color(0.51, 0.55, 0.51), "WaterDepot")
    _box(self, Vector3(5.7, 0.34, 4.9), Vector3(10.0, 1.75, 26.0), Color(0.18, 0.23, 0.22), "DepotRoof")
    _cylinder(self, 1.25, 3.1, Vector3(10.0, -0.25, 22.8), Color(0.53, 0.63, 0.61), 0.3)
    _cylinder(self, 1.34, 0.15, Vector3(10.0, 1.33, 22.8), Color(0.22, 0.31, 0.30), 0.25)
    _box(self, Vector3(2.4, 0.14, 1.5), Vector3(10.0, -0.62, 20.0), Color(0.77, 0.60, 0.27), "SalePlatform")

func _build_workshop() -> void:
    _box(self, Vector3(7.0, 3.4, 6.0), WORKSHOP_SPOT + Vector3(0, 1.5, 0), Color(0.38, 0.40, 0.36), "WorkshopBuilding")
    _box(self, Vector3(7.6, 0.35, 6.6), WORKSHOP_SPOT + Vector3(0, 3.3, 0), Color(0.16, 0.21, 0.20), "WorkshopRoof")
    _box(self, Vector3(3.0, 2.4, 0.12), WORKSHOP_SPOT + Vector3(0, 1.2, -3.08), Color(0.10, 0.15, 0.15), "WorkshopDoor")
    _box(self, Vector3(3.6, 0.15, 0.18), WORKSHOP_SPOT + Vector3(0, 3.7, -3.15), Color(0.78, 0.59, 0.26), "WorkshopSign")
    _box(self, Vector3(9.0, 0.16, 8.0), WORKSHOP_SPOT + Vector3(0, -0.75, 0), Color(0.30, 0.29, 0.24), "WorkshopYard")
    for i in range(3):
        _cylinder(self, 0.18, 2.4, WORKSHOP_SPOT + Vector3(-2.2 + i * 2.2, 0.3, -3.3), Color(0.16, 0.21, 0.20))

func _build_forests() -> void:
    # Forest silhouettes are built from custom organic meshes, not sphere crowns.
    # MultiMesh keeps the large tree count affordable on mobile GPUs.
    var tree_positions: Array[Vector3] = []
    for i in range(220):
        var angle := float(i) * 2.399963
        var radius := 36.0 + float((i * 37) % 70)
        var x := cos(angle) * radius
        var z := sin(angle) * radius
        if Vector2(x, z).length() < 32.0:
            continue
        if absf(x + 16.0) < 10.0 and absf(z - 23.0) < 10.0:
            continue
        tree_positions.append(Vector3(x, -1.38, z))

    var trunk_mm := MultiMesh.new()
    trunk_mm.transform_format = MultiMesh.TRANSFORM_3D
    trunk_mm.use_colors = true
    trunk_mm.mesh = _make_organic_trunk_mesh()
    trunk_mm.instance_count = tree_positions.size()

    var foliage_mm := MultiMesh.new()
    foliage_mm.transform_format = MultiMesh.TRANSFORM_3D
    foliage_mm.use_colors = true
    foliage_mm.mesh = _make_organic_foliage_mesh()
    foliage_mm.instance_count = tree_positions.size() * 5

    var foliage_colors := [
        Color(0.17, 0.29, 0.16),
        Color(0.20, 0.34, 0.18),
        Color(0.14, 0.25, 0.13),
        Color(0.23, 0.35, 0.19),
        Color(0.18, 0.30, 0.17)
    ]

    for i in range(tree_positions.size()):
        var base := tree_positions[i]
        var seed := float(i) * 1.731
        var height_scale := 0.82 + float((i * 17) % 45) / 100.0
        var lean := Vector3(sin(seed) * 0.12, 0.0, cos(seed * 0.7) * 0.12)
        var trunk_basis := Basis(Vector3.UP, seed * 0.3).scaled(Vector3(height_scale, height_scale, height_scale))
        trunk_mm.set_instance_transform(i, Transform3D(trunk_basis, base + lean))
        trunk_mm.set_instance_color(i, Color(0.72 + float(i % 5) * 0.035, 0.68, 0.59))

        var crown_height := 3.25 * height_scale
        var crown_width := 1.35 * height_scale
        var offsets := [
            Vector3(0.0, crown_height, 0.0),
            Vector3(-0.72, crown_height - 0.35, 0.12),
            Vector3(0.66, crown_height - 0.48, -0.22),
            Vector3(0.12, crown_height + 0.52, 0.16),
            Vector3(-0.18, crown_height - 0.75, -0.62)
        ]
        for j in range(5):
            var idx := i * 5 + j
            var size := crown_width * (0.72 if j > 0 else 0.88)
            var cluster_basis := Basis(Vector3.UP, seed + float(j) * 1.17).scaled(
                Vector3(size * (1.0 + sin(seed + float(j)) * 0.12),
                size * (0.88 + float(j % 3) * 0.08),
                size * (0.92 + cos(seed * 0.8 + float(j)) * 0.1))
            )
            var cluster_pos := base + lean + offsets[j] * height_scale
            foliage_mm.set_instance_transform(idx, Transform3D(cluster_basis, cluster_pos))
            foliage_mm.set_instance_color(idx, foliage_colors[(i + j) % foliage_colors.size()])

    var bark_material := StandardMaterial3D.new()
    bark_material.vertex_color_use_as_albedo = true
    bark_material.roughness = 1.0
    var trunks := MultiMeshInstance3D.new()
    trunks.name = "OrganicTreeTrunks"
    trunks.multimesh = trunk_mm
    trunks.material_override = bark_material
    trunks.visibility_range_end = 145.0
    trunks.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_ON
    add_child(trunks)

    var leaf_material := StandardMaterial3D.new()
    leaf_material.vertex_color_use_as_albedo = true
    leaf_material.roughness = 0.96
    leaf_material.cull_mode = BaseMaterial3D.CULL_DISABLED
    var crowns := MultiMeshInstance3D.new()
    crowns.name = "OrganicLeafCanopies"
    crowns.multimesh = foliage_mm
    crowns.material_override = leaf_material
    crowns.visibility_range_end = 145.0
    crowns.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_ON
    add_child(crowns)

func _make_organic_trunk_mesh() -> ArrayMesh:
    var surface := SurfaceTool.new()
    surface.begin(Mesh.PRIMITIVE_TRIANGLES)
    var sides := 9
    var rings := 7
    for ring in range(rings):
        var t0 := float(ring) / float(rings - 1)
        var t1 := float(ring + 1) / float(rings - 1) if ring < rings - 1 else t0
        if ring == rings - 1:
            continue
        for side in range(sides):
            var a0 := TAU * float(side) / float(sides)
            var a1 := TAU * float(side + 1) / float(sides)
            var p00 := _trunk_point(t0, a0)
            var p01 := _trunk_point(t0, a1)
            var p10 := _trunk_point(t1, a0)
            var p11 := _trunk_point(t1, a1)
            surface.set_color(Color(0.48 + 0.12 * sin(a0 * 3.0), 0.34, 0.22))
            surface.add_vertex(p00)
            surface.add_vertex(p10)
            surface.add_vertex(p11)
            surface.add_vertex(p00)
            surface.add_vertex(p11)
            surface.add_vertex(p01)
    surface.generate_normals()
    return surface.commit()

func _trunk_point(height_ratio: float, angle: float) -> Vector3:
    var radius := lerpf(0.23, 0.055, height_ratio) * (1.0 + 0.09 * sin(angle * 3.0 + height_ratio * 5.0))
    var bend_x := sin(height_ratio * 2.2) * 0.12
    var bend_z := cos(height_ratio * 1.8) * 0.10
    return Vector3(cos(angle) * radius + bend_x, height_ratio * 5.3, sin(angle) * radius + bend_z)

func _make_organic_foliage_mesh() -> ArrayMesh:
    var surface := SurfaceTool.new()
    surface.begin(Mesh.PRIMITIVE_TRIANGLES)
    var latitudes := 12
    var longitudes := 18
    for lat in range(latitudes):
        for lon in range(longitudes):
            var u0 := float(lon) / float(longitudes)
            var u1 := float(lon + 1) / float(longitudes)
            var v0 := float(lat) / float(latitudes)
            var v1 := float(lat + 1) / float(latitudes)
            var p00 := _foliage_point(u0, v0)
            var p10 := _foliage_point(u0, v1)
            var p11 := _foliage_point(u1, v1)
            var p01 := _foliage_point(u1, v0)
            surface.set_color(Color(0.82, 0.9, 0.78))
            surface.add_vertex(p00)
            surface.add_vertex(p10)
            surface.add_vertex(p11)
            surface.add_vertex(p00)
            surface.add_vertex(p11)
            surface.add_vertex(p01)
    surface.generate_normals()
    return surface.commit()

func _foliage_point(u: float, v: float) -> Vector3:
    var theta := u * TAU
    var phi := (v - 0.5) * PI
    var irregular := 1.0 + 0.075 * sin(theta * 3.0 + phi * 4.0) + 0.045 * cos(theta * 5.0 - phi * 3.0)
    var horizontal := cos(phi) * irregular
    var x := cos(theta) * horizontal
    var z := sin(theta) * horizontal
    var y := sin(phi) * irregular
    # Flatten the underside slightly and break the perfect sphere silhouette.
    y += 0.045 * sin(theta * 4.0) * cos(phi)
    return Vector3(x, y, z)

func _build_reeds() -> void:
    var reed_mm := MultiMesh.new()
    var mesh := CylinderMesh.new()
    mesh.top_radius = 0.015
    mesh.bottom_radius = 0.035
    mesh.height = 0.9
    reed_mm.mesh = mesh
    reed_mm.transform_format = MultiMesh.TRANSFORM_3D
    reed_mm.instance_count = 240
    for i in range(240):
        var angle := TAU * float(i) / 240.0
        var radius := 25.0 + float(i % 7) * 0.18
        var pos := Vector3(cos(angle) * radius, -0.08, sin(angle) * radius * 0.8)
        var basis := Basis(Vector3.UP, angle * 0.3).scaled(Vector3.ONE * (0.7 + float(i % 5) * 0.12))
        reed_mm.set_instance_transform(i, Transform3D(basis, pos))
    var reeds := MultiMeshInstance3D.new()
    reeds.multimesh = reed_mm
    reeds.material_override = _mat(Color(0.27, 0.34, 0.16), 1.0)
    add_child(reeds)

func _build_rocks() -> void:
    var rock_mesh := SphereMesh.new()
    rock_mesh.radius = 1.0
    rock_mesh.height = 2.0
    var instances := MultiMesh.new()
    instances.mesh = rock_mesh
    instances.transform_format = MultiMesh.TRANSFORM_3D
    instances.instance_count = 90
    for i in range(90):
        var angle := float(i) * 2.399963
        var radius := 32.0 + float((i * 19) % 55)
        var x := cos(angle) * radius
        var z := sin(angle) * radius
        var size := 0.5 + float(i % 5) * 0.28
        var basis := Basis(Vector3.UP, angle).scaled(Vector3(1.4 * size, 0.65 * size, 1.1 * size))
        instances.set_instance_transform(i, Transform3D(basis, Vector3(x, -1.05 + size * 0.25, z)))
    var rock_field := MultiMeshInstance3D.new()
    rock_field.multimesh = instances
    rock_field.material_override = _mat(Color(0.32, 0.34, 0.31), 1.0)
    rock_field.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
    rock_field.visibility_range_end = 105.0
    add_child(rock_field)

func _build_distant_ridges() -> void:
    for i in range(16):
        var angle := TAU * float(i) / 16.0
        var radius := 105.0
        var pos := Vector3(cos(angle) * radius, 2.5, sin(angle) * radius)
        var ridge := _sphere(self, 15.0 + float(i % 4) * 3.0, pos, Color(0.22, 0.31, 0.24), Vector3(2.0, 1.15, 1.4))
        ridge.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF

func _build_world_barriers() -> void:
    var walls := [
        [Vector3(0, 12, -WORLD_LIMIT), Vector3(WORLD_LIMIT * 2.0, 28, 2)],
        [Vector3(0, 12, WORLD_LIMIT), Vector3(WORLD_LIMIT * 2.0, 28, 2)],
        [Vector3(-WORLD_LIMIT, 12, 0), Vector3(2, 28, WORLD_LIMIT * 2.0)],
        [Vector3(WORLD_LIMIT, 12, 0), Vector3(2, 28, WORLD_LIMIT * 2.0)]
    ]
    for item in walls:
        var wall := StaticBody3D.new()
        wall.position = item[0]
        var collision := CollisionShape3D.new()
        var shape := BoxShape3D.new()
        shape.size = item[1]
        collision.shape = shape
        wall.add_child(collision)
        add_child(wall)


func _build_discoveries() -> void:
    var boat := Node3D.new()
    _box(boat, Vector3(4.8, 0.32, 1.25), Vector3.ZERO, Color(0.28, 0.19, 0.12), "OldBoat")
    _box(boat, Vector3(3.0, 0.12, 0.18), Vector3(0, 0.32, 0), Color(0.44, 0.31, 0.19), "BoatSeat")
    boat.position = Vector3(-12, -1.82, -5)
    add_child(boat)
    discovery_nodes.append(boat)
    var pipe := Node3D.new()
    _cylinder(pipe, 0.26, 3.0, Vector3.ZERO, Color(0.36, 0.41, 0.38))
    _box(pipe, Vector3(2.8, 0.18, 0.18), Vector3(0, 1.15, 0), Color(0.57, 0.48, 0.30))
    pipe.position = Vector3(13, -1.8, -7)
    add_child(pipe)
    discovery_nodes.append(pipe)
    var cave := Node3D.new()
    _sphere(cave, 3.3, Vector3.ZERO, Color(0.24, 0.27, 0.25), Vector3(1.5, 0.55, 1.0))
    _sphere(cave, 1.0, Vector3(0, 0.65, 0), Color(0.06, 0.09, 0.08), Vector3(1.4, 0.7, 0.9))
    cave.position = Vector3(-3, -1.9, -11)
    add_child(cave)
    discovery_nodes.append(cave)
    var spring := Node3D.new()
    _cylinder(spring, 1.5, 0.25, Vector3.ZERO, Color(0.38, 0.48, 0.42))
    _cylinder(spring, 0.9, 0.1, Vector3(0, 0.18, 0), Color(0.12, 0.36, 0.37), 0.2)
    spring.position = Vector3(7, -1.95, 8)
    add_child(spring)
    discovery_nodes.append(spring)
    var machine := Node3D.new()
    _box(machine, Vector3(3.0, 2.0, 2.0), Vector3.ZERO, Color(0.27, 0.33, 0.31))
    _cylinder(machine, 0.65, 0.3, Vector3(0, 1.12, 0), Color(0.72, 0.53, 0.24))
    machine.position = Vector3(17, -1.9, 2)
    add_child(machine)
    discovery_nodes.append(machine)
    for node in discovery_nodes:
        node.visible = false

func _spawn_player() -> void:
    player = PLAYER_SCRIPT.new()
    player.name = "Player"
    player.position = Vector3(1.5, -0.95, 28.0)
    add_child(player)

func _build_hud() -> void:
    hud = CanvasLayer.new()
    hud.layer = 5
    add_child(hud)
    var root := Control.new()
    root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
    hud.add_child(root)

    var title := _label("EMPTY THE LAKE", 22, Color(0.94, 0.96, 0.92))
    title.position = Vector2(22, 15)
    root.add_child(title)
    stats_label = _label("", 15, Color(0.92, 0.95, 0.91))
    stats_label.position = Vector2(22, 48)
    stats_label.custom_minimum_size = Vector2(330, 48)
    root.add_child(stats_label)
    progress_bar = ProgressBar.new()
    progress_bar.position = Vector2(22, 104)
    progress_bar.size = Vector2(300, 13)
    progress_bar.max_value = LAKE_TARGET
    progress_bar.show_percentage = false
    root.add_child(progress_bar)
    hint_label = _label("Approche-toi de la pompe.", 14, Color(0.95, 0.82, 0.54))
    hint_label.position = Vector2(22, 127)
    hint_label.custom_minimum_size = Vector2(460, 36)
    root.add_child(hint_label)
    discovery_label = _label("", 14, Color(0.63, 0.85, 0.74))
    discovery_label.position = Vector2(22, 166)
    root.add_child(discovery_label)

    upgrade_toggle_button = _ui_button(root, "AMÉLIORATIONS", Vector2(-210, 18), Vector2(190, 48))
    upgrade_toggle_button.anchor_left = 1.0
    upgrade_toggle_button.anchor_right = 1.0
    upgrade_toggle_button.pressed.connect(_toggle_upgrade_menu)
    upgrade_panel = _make_panel(root, Vector2(-310, 76), Vector2(290, 330))
    _panel_title(upgrade_panel, "ATELIER — AMÉLIORATIONS")
    _menu_button(upgrade_panel, "Pompe renforcée", _upgrade_pump)
    _menu_button(upgrade_panel, "Réservoir agrandi", _upgrade_capacity)
    _menu_button(upgrade_panel, "Bottes de terrain", _upgrade_speed)
    _menu_button(upgrade_panel, "Installer une pompe auto", _buy_auto_pump)
    _menu_button(upgrade_panel, "Nouveau contrat", _start_new_contract)
    _menu_button(upgrade_panel, "Fermer", _toggle_upgrade_menu)
    upgrade_panel.visible = false

    build_hint = _label("ATELIER À PROXIMITÉ — CONSTRUIRE", 13, Color(0.95, 0.80, 0.43))
    build_hint.anchor_left = 0.5
    build_hint.anchor_right = 0.5
    build_hint.anchor_top = 1.0
    build_hint.anchor_bottom = 1.0
    build_hint.position = Vector2(-150, -220)
    build_hint.size = Vector2(300, 30)
    build_hint.visible = false
    root.add_child(build_hint)
    build_toggle_button = _ui_button(root, "CONSTRUIRE", Vector2(-210, -160), Vector2(190, 52))
    build_toggle_button.pressed.connect(_toggle_build_menu)
    build_toggle_button.anchor_left = 1.0
    build_toggle_button.anchor_right = 1.0
    build_toggle_button.anchor_top = 1.0
    build_toggle_button.anchor_bottom = 1.0
    build_toggle_button.visible = false
    build_panel = _make_panel(root, Vector2(-310, -520), Vector2(290, 340))
    build_panel.anchor_top = 1.0
    build_panel.anchor_bottom = 1.0
    _panel_title(build_panel, "CHANTIER — CONSTRUCTION")
    _menu_button(build_panel, "Pompe de terrain — 180 $", _build_extra_pump)
    _menu_button(build_panel, "Cuve de stockage — 240 $", _build_storage_tank)
    _menu_button(build_panel, "Canalisation — 120 $", _build_pipe)
    _menu_button(build_panel, "Abri de travail — 350 $", _build_shed)
    _menu_button(build_panel, "Fermer le chantier", _toggle_build_menu)
    build_panel.visible = false

    pump_button = _ui_button(root, "MAINTENIR POUR POMPER", Vector2(-300, -92), Vector2(270, 66))
    pump_button.anchor_left = 1.0
    pump_button.anchor_right = 1.0
    pump_button.anchor_top = 1.0
    pump_button.anchor_bottom = 1.0
    pump_button.button_down.connect(func(): Input.action_press("pump"))
    pump_button.button_up.connect(func(): Input.action_release("pump"))
    sell_button = _ui_button(root, "VENDRE", Vector2(-300, -168), Vector2(270, 58))
    sell_button.anchor_left = 1.0
    sell_button.anchor_right = 1.0
    sell_button.anchor_top = 1.0
    sell_button.anchor_bottom = 1.0
    sell_button.pressed.connect(_sell_water)
    sell_button.visible = false

    _touch_move_button(root, "◀", Vector2(22, -112), "move_left")
    _touch_move_button(root, "▶", Vector2(142, -112), "move_right")
    _touch_move_button(root, "▲", Vector2(82, -172), "move_forward")
    _touch_move_button(root, "▼", Vector2(82, -52), "move_back")

func _label(text_value: String, size: int, color: Color) -> Label:
    var label := Label.new()
    label.text = text_value
    label.add_theme_font_size_override("font_size", size)
    label.add_theme_color_override("font_color", color)
    label.add_theme_color_override("font_shadow_color", Color(0, 0, 0, 0.7))
    label.add_theme_constant_override("shadow_offset_x", 1)
    label.add_theme_constant_override("shadow_offset_y", 2)
    return label

func _ui_button(parent: Control, text_value: String, offset: Vector2, button_size: Vector2) -> Button:
    var button := Button.new()
    button.text = text_value
    button.position = offset
    button.size = button_size
    button.add_theme_font_size_override("font_size", 14)
    var normal := StyleBoxFlat.new()
    normal.bg_color = Color(0.08, 0.15, 0.14, 0.92)
    normal.border_color = Color(0.44, 0.55, 0.43)
    normal.set_border_width_all(1)
    normal.set_corner_radius_all(8)
    button.add_theme_stylebox_override("normal", normal)
    var hover := normal.duplicate()
    hover.bg_color = Color(0.16, 0.25, 0.20, 0.98)
    button.add_theme_stylebox_override("hover", hover)
    parent.add_child(button)
    return button

func _make_panel(parent: Control, offset: Vector2, panel_size: Vector2) -> PanelContainer:
    var panel := PanelContainer.new()
    panel.anchor_left = 1.0
    panel.anchor_right = 1.0
    panel.position = offset
    panel.size = panel_size
    var style := StyleBoxFlat.new()
    style.bg_color = Color(0.035, 0.075, 0.068, 0.96)
    style.border_color = Color(0.38, 0.49, 0.39, 0.9)
    style.set_border_width_all(1)
    style.set_corner_radius_all(12)
    style.content_margin_left = 12
    style.content_margin_right = 12
    style.content_margin_top = 12
    style.content_margin_bottom = 12
    panel.add_theme_stylebox_override("panel", style)
    parent.add_child(panel)
    var column := VBoxContainer.new()
    column.add_theme_constant_override("separation", 7)
    panel.add_child(column)
    return panel

func _panel_title(panel: PanelContainer, title: String) -> void:
    var column := panel.get_child(0) as VBoxContainer
    var label := _label(title, 16, Color(0.85, 0.75, 0.48))
    column.add_child(label)

func _menu_button(panel: PanelContainer, title: String, callback: Callable) -> void:
    var column := panel.get_child(0) as VBoxContainer
    var button := Button.new()
    button.text = title
    button.custom_minimum_size = Vector2(250, 40)
    button.add_theme_font_size_override("font_size", 13)
    button.pressed.connect(callback)
    column.add_child(button)

func _touch_move_button(root: Control, title: String, offset: Vector2, action: String) -> void:
    var button := Button.new()
    button.text = title
    button.position = offset
    button.size = Vector2(54, 50)
    button.anchor_top = 1.0
    button.anchor_bottom = 1.0
    button.button_down.connect(func(): Input.action_press(action))
    button.button_up.connect(func(): Input.action_release(action))
    root.add_child(button)

func _toggle_upgrade_menu() -> void:
    if upgrade_panel:
        upgrade_panel.visible = not upgrade_panel.visible
        if upgrade_panel.visible:
            build_panel.visible = false

func _toggle_build_menu() -> void:
    if player.global_position.distance_to(WORKSHOP_SPOT) > 6.0:
        hint_label.text = "Le chantier est dans l'atelier. Approche-toi du bâtiment."
        return
    build_panel.visible = not build_panel.visible
    if build_panel.visible:
        upgrade_panel.visible = false

func _sell_water() -> void:
    if player.global_position.distance_to(SELL_SPOT) > 6.0:
        hint_label.text = "Tu dois rejoindre le dépôt pour vendre ta cargaison."
        return
    if carried <= 0.0:
        hint_label.text = "Ton réservoir est vide."
        return
    var earned := carried * _sale_price()
    money += earned
    carried = 0.0
    hint_label.text = "Livraison terminée : +%.1f $." % earned

func _upgrade_pump() -> void:
    var cost := 45.0 * pow(1.68, pump_level)
    if _pay(cost):
        pump_level += 1
        pump_rate *= 1.48
        hint_label.text = "Pompe améliorée : %.2f L/s." % pump_rate

func _upgrade_capacity() -> void:
    var cost := 60.0 * pow(1.62, tank_level)
    if _pay(cost):
        tank_level += 1
        capacity *= 1.45
        hint_label.text = "Capacité du réservoir : %.0f L." % capacity

func _upgrade_speed() -> void:
    var cost := 90.0 * pow(1.8, speed_level)
    if _pay(cost):
        speed_level += 1
        player.move_speed += 0.55
        hint_label.text = "Équipement amélioré."

func _buy_auto_pump() -> void:
    var cost := 300.0 * pow(2.0, auto_pumps)
    if _pay(cost):
        auto_pumps += 1
        auto_rate += 0.75 * pow(1.65, auto_pumps - 1)
        hint_label.text = "Pompe automatique installée."

func _build_extra_pump() -> void:
    if not _pay(180.0):
        return
    var pos := WORKSHOP_SPOT + Vector3(6.0 + float(built_count % 3) * 2.0, -0.4, 3.0 + float(built_count / 3) * 2.0)
    _cylinder(self, 0.55, 1.3, pos, Color(0.22, 0.38, 0.39), 0.3)
    _cylinder(self, 0.12, 1.7, pos + Vector3(0, 1.0, 0), Color(0.67, 0.68, 0.62), 0.25)
    built_count += 1
    auto_pumps += 1
    auto_rate += 0.45
    hint_label.text = "Pompe installée : production automatique augmentée."

func _build_storage_tank() -> void:
    if not _pay(240.0):
        return
    var pos := WORKSHOP_SPOT + Vector3(6.0 + float(built_count % 3) * 2.2, 0.0, -4.0)
    _cylinder(self, 1.05, 2.5, pos, Color(0.42, 0.52, 0.51), 0.3)
    _cylinder(self, 1.08, 0.12, pos + Vector3(0, 1.3, 0), Color(0.18, 0.25, 0.24), 0.3)
    capacity += 35.0
    built_count += 1
    hint_label.text = "Cuve installée : capacité augmentée de 35 L."

func _build_pipe() -> void:
    if not _pay(120.0):
        return
    var pos := WORKSHOP_SPOT + Vector3(4.0, -0.25, -5.0 + float(built_count % 4) * 1.1)
    var pipe := _cylinder(self, 0.16, 4.0, pos, Color(0.29, 0.34, 0.33), 0.3)
    pipe.rotation.z = PI / 2.0
    built_count += 1
    hint_label.text = "Canalisation ajoutée au chantier."

func _build_shed() -> void:
    if not _pay(350.0):
        return
    var pos := WORKSHOP_SPOT + Vector3(8.0, 0.0, 7.0)
    _box(self, Vector3(4.0, 2.7, 3.5), pos + Vector3(0, 1.1, 0), Color(0.36, 0.40, 0.35), "NewShed")
    _box(self, Vector3(4.4, 0.2, 3.9), pos + Vector3(0, 2.5, 0), Color(0.17, 0.22, 0.20), "NewShedRoof")
    built_count += 1
    hint_label.text = "Abri construit."

func _pay(cost: float) -> bool:
    if money < cost:
        hint_label.text = "Fonds insuffisants : il te faut %.0f $." % cost
        return false
    money -= cost
    return true

func _production_multiplier() -> float:
    var bonus := 1.0 + float(prestige) * 0.6
    var progress := total_removed / LAKE_TARGET
    if progress >= 0.85:
        bonus *= 2.7
    elif progress >= 0.60:
        bonus *= 1.9
    elif progress >= 0.30:
        bonus *= 1.4
    return bonus

func _sale_price() -> float:
    return 0.38 * (1.0 + float(prestige) * 0.2)

func _update_water(delta: float) -> void:
    var progress := clampf(total_removed / LAKE_TARGET, 0.0, 1.0)
    water_mesh.position.y = lerpf(water_mesh.position.y, -0.48 - progress * 1.45, minf(delta * 1.6, 1.0))
    water_mesh.visible = progress < 0.999
    water_mesh.scale = Vector3.ONE * (1.0 - progress * 0.04)

func _check_discoveries() -> void:
    var thresholds := [0.10, 0.28, 0.48, 0.70, 0.90]
    var names := ["Une barque enfouie", "Une conduite ancienne", "Une cavité naturelle", "Une source minérale", "Une vieille machine"]
    var progress := total_removed / LAKE_TARGET
    for i in range(thresholds.size()):
        if progress >= thresholds[i] and not discovered[i]:
            discovered[i] = true
            discovery_nodes[i].visible = true
            var reward := 100.0 * pow(2.0, i)
            money += reward
            discovery_label.text = "DÉCOUVERTE : " + names[i] + " — bonus %.0f $." % reward

func _start_new_contract() -> void:
    if total_removed < LAKE_TARGET:
        hint_label.text = "Termine le drainage avant de commencer un autre contrat."
        return
    prestige += 1
    money = 0.0
    total_removed = 0.0
    carried = 0.0
    capacity = 18.0
    pump_rate = 0.8
    pump_level = 0
    tank_level = 0
    speed_level = 0
    auto_pumps = 0
    auto_rate = 0.0
    player.move_speed = 4.8
    discovered = [false, false, false, false, false]
    for node in discovery_nodes:
        node.visible = false
    hint_label.text = "Nouveau contrat accepté. Bonus permanent x%.2f." % (1.0 + float(prestige) * 0.6)

func _refresh_hud() -> void:
    if stats_label == null:
        return
    var progress := total_removed / LAKE_TARGET * 100.0
    stats_label.text = "CAPITAL  %.0f $     CUVE  %.1f / %.0f L\nBASSIN  %.1f %%     POMPES AUTO  %d" % [money, carried, capacity, progress, auto_pumps]
    progress_bar.value = total_removed
    pump_button.text = "MAINTENIR POUR POMPER  ·  %.1f L/s" % (pump_rate * _production_multiplier())
