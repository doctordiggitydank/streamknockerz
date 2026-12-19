import React, { useEffect, useRef } from 'react'
import * as THREE from 'three'
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js'

/**
 * The two 3D moments on the bar:
 *  - LogoScene: the StreamKnockerz logo rotating in 3D space during The Game Begins
 *    lobby (DoctorDiggityDank's Blender build, first Blender piece).
 *  - PepperScene: the content-rating badge — ONE chili pepper (the second Blender
 *    piece) whose body material retints at runtime: green = Mild, red = Spicy,
 *    RGB-cycling + sparkle = Extra Spicy. The green top stays constant.
 */

function useThreeScene(w, h, setup, tick, deps) {
  const ref = useRef(null)
  useEffect(() => {
    const canvas = ref.current
    if (!canvas) return
    const renderer = new THREE.WebGLRenderer({ canvas, alpha: true, antialias: true })
    renderer.setSize(w, h, false)
    const scene = new THREE.Scene()
    const camera = new THREE.PerspectiveCamera(35, w / h, 0.1, 100)
    camera.position.set(0, 0, 6)
    const lights = new THREE.Group()
    lights.add(new THREE.AmbientLight(0xffffff, 0.7))
    const key = new THREE.DirectionalLight(0xffffff, 2.2)
    key.position.set(3, 4, 5)
    lights.add(key)
    const rim = new THREE.DirectionalLight(0x8f00ff, 1.4)
    rim.position.set(-4, -2, 3)
    lights.add(rim)
    scene.add(lights)
    const disposeExtra = setup(scene, camera) || (() => {})
    let raf = 0
    const clock = new THREE.Clock()
    const loop = () => {
      const dt = clock.getDelta()
      tick(scene, camera, dt, clock.elapsedTime)
      renderer.render(scene, camera)
      raf = requestAnimationFrame(loop)
    }
    loop()
    return () => {
      cancelAnimationFrame(raf)
      disposeExtra()
      renderer.dispose()
    }
  }, deps)
  return ref
}

export function LogoScene() {
  const groupRef = useRef(null)
  const ref = useThreeScene(460, 460, (scene) => {
    const group = new THREE.Group()
    scene.add(group)
    groupRef.current = group
    new GLTFLoader().load(
      'models/3dlogoforweb.glb',
      (gltf) => {
        const model = gltf.scene
        // Center and fit the logo into the lobby's right panel.
        const box = new THREE.Box3().setFromObject(model)
        const size = new THREE.Vector3()
        const center = new THREE.Vector3()
        box.getSize(size)
        box.getCenter(center)
        const scale = 4.4 / Math.max(size.x, size.y, size.z)
        model.scale.setScalar(scale)
        model.position.sub(center.clone().multiplyScalar(scale))
        group.add(model)
      },
      undefined,
      () => { /* the show goes on without the logo */ },
    )
    return () => { groupRef.current = null }
  }, (scene, camera, dt, t) => {
    const g = groupRef.current
    if (g) {
      g.rotation.y += dt * 0.9
      g.rotation.x = Math.sin(t * 0.6) * 0.12
      g.position.y = Math.sin(t * 1.2) * 0.08
    }
  }, [])
  return <canvas ref={ref} width={460} height={460} className="three-canvas" />
}

/**
 * NonGame's brand mark: the same 3D logo, but FLOATING IN PLACE instead of
 * spinning — a slow hover bob, a gentle yaw sway that never turns fully around,
 * and a whisper of tilt (operator direction, 2026-12-19).
 */
export function FloatingLogo() {
  const groupRef = useRef(null)
  const ref = useThreeScene(700, 290, (scene) => {
    const group = new THREE.Group()
    scene.add(group)
    groupRef.current = group
    new GLTFLoader().load(
      'models/3dlogoforweb.glb',
      (gltf) => {
        const model = gltf.scene
        // The GLB is authored lying flat — top surface aimed straight up, so the
        // camera was staring at its underside. Pitch it +90° so the top surface
        // faces the viewer (operator fix, 2026-12-19).
        model.rotation.x = Math.PI / 2
        model.updateMatrixWorld(true)
        const box = new THREE.Box3().setFromObject(model)
        const size = new THREE.Vector3()
        const center = new THREE.Vector3()
        box.getSize(size)
        box.getCenter(center)
        const scale = 5.6 / Math.max(size.x, size.y, size.z)
        model.scale.setScalar(scale)
        model.position.sub(center.clone().multiplyScalar(scale))
        group.add(model)
      },
      undefined,
      () => { /* the show goes on without the logo */ },
    )
    return () => { groupRef.current = null }
  }, (scene, camera, dt, t) => {
    const g = groupRef.current
    if (g) {
      g.rotation.y = Math.sin(t * 0.45) * 0.16   // sway, never a full turn (subtle, per operator)
      g.rotation.x = Math.sin(t * 0.8) * 0.05    // whisper of tilt
      g.position.y = Math.sin(t * 1.1) * 0.08    // the hover bob (subtle, per operator)
    }
  }, [])
  return <canvas ref={ref} width={700} height={290} className="three-canvas ng-logo3d" />
}

const RATING_COLORS = {
  MILD: 0x2bbb24,      // green body
  SPICY: 0xc21515,     // red body (the shipped default)
}

export function PepperScene({ rating }) {
  const bodyRef = useRef(null)
  const sparkleRef = useRef([])
  const hueRef = useRef(0)

  const ref = useThreeScene(300, 300, (scene) => {
    const group = new THREE.Group()
    scene.add(group)
    new GLTFLoader().load(
      'models/chilipepperforweb.glb',
      (gltf) => {
        const model = gltf.scene
        const box = new THREE.Box3().setFromObject(model)
        const size = new THREE.Vector3()
        const center = new THREE.Vector3()
        box.getSize(size)
        box.getCenter(center)
        const scale = 3.6 / Math.max(size.x, size.y, size.z)
        model.scale.setScalar(scale)
        model.position.sub(center.clone().multiplyScalar(scale))
        model.traverse((child) => {
          if (child.isMesh) {
            const name = child.material?.name
            if (name === 'PepperBodyColor') bodyRef.current = child.material
          }
        })
        group.add(model)
      },
      undefined,
      () => { /* placeholder styling covers if the model can't load */ },
    )
    // Sparkles for Extra Spicy: tiny additive points drifting around the pepper.
    const sparkleCount = 40
    const positions = new Float32Array(sparkleCount * 3)
    for (let i = 0; i < sparkleCount; i++) {
      positions[i * 3] = (Math.random() - 0.5) * 5
      positions[i * 3 + 1] = (Math.random() - 0.5) * 5
      positions[i * 3 + 2] = (Math.random() - 0.5) * 3
    }
    const geo = new THREE.BufferGeometry()
    geo.setAttribute('position', new THREE.BufferAttribute(positions, 3))
    const mat = new THREE.PointsMaterial({
      color: 0xffffff, size: 0.12, transparent: true, opacity: 0,
      blending: THREE.AdditiveBlending, depthWrite: false,
    })
    const points = new THREE.Points(geo, mat)
    scene.add(points)
    sparkleRef.current = [points, mat]
    return () => { bodyRef.current = null; sparkleRef.current = [] }
  }, (scene, camera, dt, t) => {
    scene.traverse((o) => { if (o.isGroup) { o.rotation.y += dt * 1.4 } })
    const mat = bodyRef.current
    if (mat) {
      if (rating === 'EXTRA_SPICY') {
        // The RGB cycle: hue spins continuously through the whole wheel.
        hueRef.current = (hueRef.current + dt * 0.6) % 1
        mat.color.setHSL(hueRef.current, 1.0, 0.5)
        if (mat.emissive) mat.emissive.setHSL(hueRef.current, 1.0, 0.18)
      } else {
        const hex = RATING_COLORS[rating] ?? RATING_COLORS.SPICY
        mat.color.setHex(hex)
        if (mat.emissive) mat.emissive.setHex(0x000000)
      }
    }
    const [points, mat2] = sparkleRef.current
    if (points && mat2) {
      const wantSparkle = rating === 'EXTRA_SPICY'
      mat2.opacity += ((wantSparkle ? 0.9 : 0) - mat2.opacity) * Math.min(1, dt * 4)
      if (wantSparkle) points.rotation.y += dt * 0.7
    }
  }, [rating])

  return <canvas ref={ref} width={300} height={300} className="three-canvas pepper" />
}
