extends CharacterBody3D
class_name LakePlayer

@export var move_speed := 4.8
@export var acceleration := 16.0
@export var braking := 22.0
@export var gravity := 23.0
@export var sprint_multiplier := 1.35
@export var look_sensitivity := 0.0025

var camera_pivot: Node3D
var camera: Camera3D
var arms_root: Node3D
var left_arm: Node3D
var right_arm: Node3D
var tool_root: Node3D
var camera_pitch := -0.08
var pumping_animation := 0.0
var step_phase := 0.0
var is_pumping := false
var touch_look_id := -1

func _ready() -> void:
    _build_body_collision()
    camera_pivot = Node3D.new()
    camera_pivot.name = "FirstPersonHead"
    camera_pivot.position = Vector3(0, 1.62, 0)
    add_child(camera_pivot)

    camera = Camera3D.new()
    camera.name = "FirstPersonCamera"
    camera.position = Vector3.ZERO
    camera.fov = 78.0
    camera.near = 0.06
    camera.far = 320.0
    camera.current = true
    camera_pivot.add_child(camera)
    _build_first_person_arms()

func _build_body_collision() -> void:
    var collision := CollisionShape3D.new()
    var capsule := CapsuleShape3D.new()
    capsule.radius = 0.34
    capsule.height = 1.72
    collision.shape = capsule
    collision.position.y = 0.86
    add_child(collision)

func _pbr(color: Color, roughness := 0.78, metallic := 0.0) -> StandardMaterial3D:
    var mat := StandardMaterial3D.new()
    mat.albedo_color = color
    mat.roughness = roughness
    mat.metallic = metallic
    return mat

func _mesh_box(parent: Node3D, size: Vector3, pos: Vector3, color: Color, roughness := 0.78) -> MeshInstance3D:
    var node := MeshInstance3D.new()
    var mesh := BoxMesh.new()
    mesh.size = size
    node.mesh = mesh
    node.position = pos
    node.material_override = _pbr(color, roughness)
    parent.add_child(node)
    return node

func _mesh_capsule(parent: Node3D, radius: float, height: float, pos: Vector3, color: Color) -> MeshInstance3D:
    var node := MeshInstance3D.new()
    var mesh := CapsuleMesh.new()
    mesh.radius = radius
    mesh.height = height
    node.mesh = mesh
    node.position = pos
    node.material_override = _pbr(color)
    parent.add_child(node)
    return node

func _build_first_person_arms() -> void:
    arms_root = Node3D.new()
    arms_root.name = "VisibleFirstPersonArms"
    arms_root.position = Vector3(0, -0.34, -0.62)
    camera.add_child(arms_root)

    var jacket := Color(0.20, 0.25, 0.24)
    var sleeve := Color(0.29, 0.34, 0.31)
    var glove := Color(0.12, 0.15, 0.14)
    var seam := Color(0.78, 0.57, 0.22)

    left_arm = Node3D.new()
    left_arm.position = Vector3(-0.31, -0.05, 0.04)
    arms_root.add_child(left_arm)
    _mesh_capsule(left_arm, 0.105, 0.52, Vector3(0, -0.16, -0.03), sleeve)
    _mesh_capsule(left_arm, 0.09, 0.28, Vector3(0.0, -0.42, -0.13), jacket)
    _mesh_box(left_arm, Vector3(0.20, 0.045, 0.19), Vector3(0, -0.31, -0.02), seam)
    _mesh_box(left_arm, Vector3(0.17, 0.11, 0.16), Vector3(0, -0.54, -0.22), glove)

    right_arm = Node3D.new()
    right_arm.position = Vector3(0.31, -0.05, 0.04)
    arms_root.add_child(right_arm)
    _mesh_capsule(right_arm, 0.105, 0.52, Vector3(0, -0.16, -0.03), sleeve)
    _mesh_capsule(right_arm, 0.09, 0.28, Vector3(0.0, -0.42, -0.13), jacket)
    _mesh_box(right_arm, Vector3(0.20, 0.045, 0.19), Vector3(0, -0.31, -0.02), seam)
    _mesh_box(right_arm, Vector3(0.17, 0.11, 0.16), Vector3(0, -0.54, -0.22), glove)

    tool_root = Node3D.new()
    tool_root.name = "PumpHandleAndHose"
    tool_root.position = Vector3(0.0, -0.48, -0.9)
    arms_root.add_child(tool_root)
    _mesh_box(tool_root, Vector3(0.075, 0.62, 0.075), Vector3(0, 0.04, 0), Color(0.67, 0.68, 0.63), 0.32)
    _mesh_box(tool_root, Vector3(0.42, 0.09, 0.11), Vector3(0, 0.28, 0), Color(0.16, 0.19, 0.19), 0.38)
    _mesh_box(tool_root, Vector3(0.10, 0.10, 0.12), Vector3(0, -0.26, 0), Color(0.78, 0.56, 0.22), 0.36)

    var hose := MeshInstance3D.new()
    var hose_mesh := TorusMesh.new()
    hose_mesh.inner_radius = 0.035
    hose_mesh.outer_radius = 0.06
    hose.mesh = hose_mesh
    hose.position = Vector3(-0.2, -0.32, 0.12)
    hose.rotation.x = 1.2
    hose.material_override = _pbr(Color(0.055, 0.075, 0.075), 0.45)
    arms_root.add_child(hose)

func _input(event: InputEvent) -> void:
    if event is InputEventMouseMotion and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
        _apply_look(event.relative.x, event.relative.y)
    elif event is InputEventScreenTouch:
        if event.pressed and event.position.x > get_viewport().get_visible_rect().size.x * 0.42:
            touch_look_id = event.index
        elif not event.pressed and event.index == touch_look_id:
            touch_look_id = -1
    elif event is InputEventScreenDrag and event.index == touch_look_id:
        _apply_look(event.relative.x * 1.3, event.relative.y * 1.3)

func _apply_look(x: float, y: float) -> void:
    rotation.y -= x * look_sensitivity
    camera_pitch = clampf(camera_pitch - y * look_sensitivity, -1.25, 1.05)
    camera_pivot.rotation.x = camera_pitch

func _physics_process(delta: float) -> void:
    var look_x := Input.get_joy_axis(0, JOY_AXIS_RIGHT_X)
    var look_y := Input.get_joy_axis(0, JOY_AXIS_RIGHT_Y)
    if absf(look_x) > 0.14:
        rotation.y -= look_x * 2.25 * delta
    if absf(look_y) > 0.14:
        camera_pitch = clampf(camera_pitch + look_y * 1.8 * delta, -1.25, 1.05)
        camera_pivot.rotation.x = camera_pitch

    var input_dir := Input.get_vector("move_left", "move_right", "move_forward", "move_back")
    var direction := global_basis * Vector3(input_dir.x, 0, input_dir.y)
    direction.y = 0.0
    var moving := direction.length() > 0.08
    if moving:
        direction = direction.normalized()
        var speed := move_speed * (sprint_multiplier if Input.is_action_pressed("sprint") else 1.0)
        velocity.x = move_toward(velocity.x, direction.x * speed, acceleration * delta)
        velocity.z = move_toward(velocity.z, direction.z * speed, acceleration * delta)
        step_phase += delta * (10.0 if Input.is_action_pressed("sprint") else 7.0)
    else:
        velocity.x = move_toward(velocity.x, 0.0, braking * delta)
        velocity.z = move_toward(velocity.z, 0.0, braking * delta)

    if not is_on_floor():
        velocity.y -= gravity * delta
    else:
        velocity.y = 0.0
    move_and_slide()
    _animate_arms(delta, moving)

func _animate_arms(delta: float, moving: bool) -> void:
    is_pumping = Input.is_action_pressed("pump")
    var bob := sin(step_phase) * 0.012 if moving else 0.0
    var sway := cos(step_phase * 0.5) * 0.008 if moving else 0.0
    arms_root.position.y = lerpf(arms_root.position.y, -0.34 + bob, minf(delta * 9.0, 1.0))
    arms_root.position.x = lerpf(arms_root.position.x, sway, minf(delta * 8.0, 1.0))
    var target := 1.0 if is_pumping else 0.0
    pumping_animation = move_toward(pumping_animation, target, delta * (5.0 if is_pumping else 7.0))
    var stroke := sin(Time.get_ticks_msec() * 0.001 * 9.0) * pumping_animation
    tool_root.position.y = -0.48 + stroke * 0.17
    tool_root.rotation.x = stroke * 0.24
    left_arm.rotation.x = -0.22 - stroke * 0.28
    right_arm.rotation.x = -0.22 + stroke * 0.28
    left_arm.rotation.z = 0.10 + pumping_animation * 0.10
    right_arm.rotation.z = -0.10 - pumping_animation * 0.10
