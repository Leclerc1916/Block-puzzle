extends CharacterBody3D
class_name LakePlayer

@export var move_speed := 5.2
@export var acceleration := 20.0
@export var braking := 25.0
@export var gravity := 24.0
@export var jump_velocity := 7.0
@export var sprint_multiplier := 1.45
@export var camera_sensitivity := 2.2

var camera_pivot: Node3D
var camera: Camera3D
var camera_pitch := -0.16
var camera_yaw := 0.0

func _ready() -> void:
    _build_character()
    camera_pivot = Node3D.new()
    camera_pivot.name = "CameraPivot"
    camera_pivot.position = Vector3(0, 1.45, 0)
    add_child(camera_pivot)

    camera = Camera3D.new()
    camera.name = "FollowCamera"
    camera.position = Vector3(0, 2.1, 7.4)
    camera.fov = 76.0
    camera.near = 0.08
    camera.far = 260.0
    camera_pivot.add_child(camera)
    camera.look_at(camera_pivot.global_position + Vector3(0, 0.9, 0), Vector3.UP)
    camera.current = true

func _build_character() -> void:
    var collision := CollisionShape3D.new()
    var capsule := CapsuleShape3D.new()
    capsule.radius = 0.36
    capsule.height = 1.72
    collision.shape = capsule
    collision.position.y = 0.86
    add_child(collision)

    var suit := StandardMaterial3D.new()
    suit.albedo_color = Color(0.94, 0.39, 0.12)
    suit.roughness = 0.72
    var dark := StandardMaterial3D.new()
    dark.albedo_color = Color(0.10, 0.17, 0.20)
    dark.roughness = 0.82
    var skin := StandardMaterial3D.new()
    skin.albedo_color = Color(0.83, 0.62, 0.43)
    var accent := StandardMaterial3D.new()
    accent.albedo_color = Color(0.96, 0.78, 0.25)
    accent.metallic = 0.18

    _add_capsule_mesh("Body", 0.37, 1.05, Vector3(0, 0.92, 0), suit)
    _add_sphere_mesh("Head", 0.23, Vector3(0, 1.62, 0), skin)
    _add_box_mesh("Backpack", Vector3(0.48, 0.55, 0.25), Vector3(0, 1.0, 0.29), dark)
    _add_box_mesh("Belt", Vector3(0.66, 0.13, 0.43), Vector3(0, 0.56, 0), dark)
    _add_box_mesh("ChestBadge", Vector3(0.18, 0.16, 0.035), Vector3(0.18, 1.18, -0.355), accent)

    var helmet := MeshInstance3D.new()
    var helmet_mesh := SphereMesh.new()
    helmet_mesh.radius = 0.245
    helmet_mesh.height = 0.22
    helmet.mesh = helmet_mesh
    helmet.position = Vector3(0, 1.78, 0)
    helmet.material_override = dark
    add_child(helmet)

func _add_capsule_mesh(mesh_name: String, radius: float, height: float, pos: Vector3, mat: Material) -> void:
    var node := MeshInstance3D.new()
    node.name = mesh_name
    var mesh := CapsuleMesh.new()
    mesh.radius = radius
    mesh.height = height
    node.mesh = mesh
    node.position = pos
    node.material_override = mat
    add_child(node)

func _add_sphere_mesh(mesh_name: String, radius: float, pos: Vector3, mat: Material) -> void:
    var node := MeshInstance3D.new()
    node.name = mesh_name
    var mesh := SphereMesh.new()
    mesh.radius = radius
    mesh.height = radius * 2.0
    node.mesh = mesh
    node.position = pos
    node.material_override = mat
    add_child(node)

func _add_box_mesh(mesh_name: String, size: Vector3, pos: Vector3, mat: Material) -> void:
    var node := MeshInstance3D.new()
    node.name = mesh_name
    var mesh := BoxMesh.new()
    mesh.size = size
    node.mesh = mesh
    node.position = pos
    node.material_override = mat
    add_child(node)

func _physics_process(delta: float) -> void:
    _update_camera(delta)
    var input_dir := Input.get_vector("move_left", "move_right", "move_forward", "move_back")
    var direction := camera_pivot.global_basis * Vector3(input_dir.x, 0, input_dir.y)
    direction.y = 0.0
    if direction.length() > 0.05:
        direction = direction.normalized()
        var speed := move_speed
        if Input.is_action_pressed("sprint"):
            speed *= sprint_multiplier
        velocity.x = move_toward(velocity.x, direction.x * speed, acceleration * delta)
        velocity.z = move_toward(velocity.z, direction.z * speed, acceleration * delta)
        rotation.y = lerp_angle(rotation.y, atan2(-direction.x, -direction.z), 12.0 * delta)
    else:
        velocity.x = move_toward(velocity.x, 0.0, braking * delta)
        velocity.z = move_toward(velocity.z, 0.0, braking * delta)

    if not is_on_floor():
        velocity.y -= gravity * delta
    else:
        if Input.is_action_just_pressed("jump"):
            velocity.y = jump_velocity
        else:
            velocity.y = 0.0
    move_and_slide()

func _update_camera(delta: float) -> void:
    var look_x := Input.get_joy_axis(0, JOY_AXIS_RIGHT_X)
    var look_y := Input.get_joy_axis(0, JOY_AXIS_RIGHT_Y)
    if absf(look_x) > 0.16:
        camera_yaw -= look_x * camera_sensitivity * delta
    if absf(look_y) > 0.16:
        camera_pitch = clampf(camera_pitch + look_y * camera_sensitivity * delta, -0.75, 0.42)
    camera_pivot.rotation.y = camera_yaw
    camera.rotation.x = camera_pitch
