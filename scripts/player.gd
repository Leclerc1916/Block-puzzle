extends CharacterBody3D
class_name LakePlayer

@export var move_speed := 6.0
@export var acceleration := 18.0
@export var gravity := 22.0
var camera_pivot: Node3D

func _ready() -> void:
    var collision := CollisionShape3D.new()
    var capsule := CapsuleShape3D.new()
    capsule.radius = 0.42
    capsule.height = 1.8
    collision.shape = capsule
    collision.position.y = 0.9
    add_child(collision)

    var body := MeshInstance3D.new()
    var mesh := CapsuleMesh.new()
    mesh.radius = 0.4
    mesh.height = 1.75
    body.mesh = mesh
    body.position.y = 0.9
    var material := StandardMaterial3D.new()
    material.albedo_color = Color(0.95, 0.58, 0.22)
    material.roughness = 0.78
    body.material_override = material
    add_child(body)

    camera_pivot = Node3D.new()
    camera_pivot.position = Vector3(0, 5.2, 8.5)
    add_child(camera_pivot)
    var camera := Camera3D.new()
    camera.position = Vector3(0, 1.2, 8.5)
    camera.look_at(Vector3(0, 1.0, 0), Vector3.UP)
    camera.current = true
    camera_pivot.add_child(camera)

func _physics_process(delta: float) -> void:
    var input_dir := Input.get_vector("move_left", "move_right", "move_forward", "move_back")
    var direction := Vector3(input_dir.x, 0, input_dir.y)
    if direction.length() > 0.05:
        direction = direction.normalized()
        velocity.x = move_toward(velocity.x, direction.x * move_speed, acceleration * delta)
        velocity.z = move_toward(velocity.z, direction.z * move_speed, acceleration * delta)
        rotation.y = lerp_angle(rotation.y, atan2(-direction.x, -direction.z), 10.0 * delta)
    else:
        velocity.x = move_toward(velocity.x, 0.0, acceleration * delta)
        velocity.z = move_toward(velocity.z, 0.0, acceleration * delta)
    if not is_on_floor():
        velocity.y -= gravity * delta
    else:
        velocity.y = 0.0
    move_and_slide()
