import React, { Component, useMemo, useRef } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { Float, OrbitControls, Sparkles } from '@react-three/drei';
import * as THREE from 'three';
import { useTheme } from '../../context/ThemeContext';
import { prefersReducedMotion, supportsWebGL } from '../../utils/webgl';

const NODE_SPECS = [
  { pos: [0, 0, 0], color: '#22D3EE', size: 0.24 },
  { pos: [1.55, 0.72, 0.45], color: '#60A5FA', size: 0.14 },
  { pos: [-1.45, 0.85, 0.3], color: '#8B5CF6', size: 0.15 },
  { pos: [1.2, -1.1, 0.65], color: '#22D3EE', size: 0.13 },
  { pos: [-1.3, -0.95, 0.5], color: '#60A5FA', size: 0.14 },
  { pos: [0.35, 1.55, -0.55], color: '#A78BFA', size: 0.12 },
  { pos: [-0.4, -1.55, -0.5], color: '#22D3EE', size: 0.12 },
  { pos: [1.85, -0.15, -0.8], color: '#8B5CF6', size: 0.11 },
  { pos: [-1.85, 0.05, -0.7], color: '#22D3EE', size: 0.11 },
  { pos: [0.85, 1.15, 1.15], color: '#38BDF8', size: 0.12 },
  { pos: [-0.95, 0.25, 1.35], color: '#A78BFA', size: 0.11 },
  { pos: [0.25, -0.65, 1.55], color: '#22D3EE', size: 0.12 },
  { pos: [0.95, -0.45, -1.45], color: '#60A5FA', size: 0.11 },
  { pos: [-0.9, 1.05, -1.2], color: '#38BDF8', size: 0.11 },
];

const EDGE_PAIRS = [
  [0, 1], [0, 2], [0, 3], [0, 4], [0, 5], [0, 6], [0, 9], [0, 10], [0, 11],
  [1, 5], [1, 7], [1, 9], [1, 3],
  [2, 5], [2, 8], [2, 10], [2, 13],
  [3, 6], [3, 7], [3, 11], [3, 12],
  [4, 6], [4, 8], [4, 10], [4, 11],
  [5, 13], [7, 12], [8, 13], [9, 10], [11, 12],
];

class WebGLErrorBoundary extends Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false };
  }

  static getDerivedStateFromError() {
    return { hasError: true };
  }

  render() {
    if (this.state.hasError) {
      return this.props.fallback;
    }
    return this.props.children;
  }
}

function CodeGraphCluster() {
  const groupRef = useRef(null);
  const coreRingRef = useRef(null);

  const lineGeometry = useMemo(() => {
    const positions = new Float32Array(EDGE_PAIRS.length * 6);
    EDGE_PAIRS.forEach(([a, b], idx) => {
      const p1 = NODE_SPECS[a].pos;
      const p2 = NODE_SPECS[b].pos;
      const offset = idx * 6;
      positions[offset] = p1[0];
      positions[offset + 1] = p1[1];
      positions[offset + 2] = p1[2];
      positions[offset + 3] = p2[0];
      positions[offset + 4] = p2[1];
      positions[offset + 5] = p2[2];
    });
    const geom = new THREE.BufferGeometry();
    geom.setAttribute('position', new THREE.BufferAttribute(positions, 3));
    return geom;
  }, []);

  useFrame((state, delta) => {
    const t = state.clock.elapsedTime;
    if (groupRef.current) {
      groupRef.current.rotation.y += delta * 0.14;
      groupRef.current.rotation.x = THREE.MathUtils.lerp(
        groupRef.current.rotation.x,
        state.pointer.y * 0.18 + Math.sin(t * 0.35) * 0.06,
        0.05
      );
      groupRef.current.rotation.z = THREE.MathUtils.lerp(
        groupRef.current.rotation.z,
        -state.pointer.x * 0.1,
        0.05
      );
    }
    if (coreRingRef.current) {
      coreRingRef.current.rotation.z -= delta * 0.3;
      coreRingRef.current.rotation.x += delta * 0.15;
    }
  });

  return (
    <group ref={groupRef}>
      {/* Wireframe orbital icosahedron */}
      <mesh>
        <icosahedronGeometry args={[1.05, 1]} />
        <meshBasicMaterial color="#38BDF8" wireframe transparent opacity={0.14} />
      </mesh>

      {/* Tilted orbital telemetry ring */}
      <mesh ref={coreRingRef} rotation={[Math.PI / 3, 0.35, 0]}>
        <torusGeometry args={[1.72, 0.012, 16, 96]} />
        <meshBasicMaterial color="#8B5CF6" transparent opacity={0.45} />
      </mesh>

      {/* Secondary tilted cyan ring */}
      <mesh rotation={[-Math.PI / 4, -0.5, 0.2]}>
        <torusGeometry args={[2.05, 0.009, 12, 96]} />
        <meshBasicMaterial color="#22D3EE" transparent opacity={0.28} />
      </mesh>

      {/* Graph edges */}
      <lineSegments geometry={lineGeometry}>
        <lineBasicMaterial color="#38BDF8" transparent opacity={0.34} />
      </lineSegments>

      {/* Code intelligence nodes */}
      {NODE_SPECS.map((node, index) => (
        <Float
          key={index}
          speed={1.4 + (index % 3) * 0.4}
          rotationIntensity={0.2}
          floatIntensity={index === 0 ? 0.1 : 0.25}
        >
          <mesh position={node.pos}>
            <sphereGeometry args={[node.size, 20, 20]} />
            <meshStandardMaterial
              color={node.color}
              emissive={node.color}
              emissiveIntensity={index === 0 ? 1.5 : 0.9}
              roughness={0.25}
              metalness={0.5}
            />
          </mesh>
        </Float>
      ))}
    </group>
  );
}

function StaticOrbitalFallback() {
  return (
    <div className="relative flex h-full w-full items-center justify-center overflow-hidden">
      <div className="absolute h-64 w-64 rounded-full bg-cyan-500/10 blur-3xl" />
      <div className="absolute h-56 w-56 translate-x-10 -translate-y-6 rounded-full bg-violet-500/15 blur-3xl" />
      <svg viewBox="0 0 360 360" className="h-72 w-72 sm:h-80 sm:w-80" aria-hidden="true">
        <defs>
          <radialGradient id="atlasCoreGlow" cx="50%" cy="50%" r="50%">
            <stop offset="0%" stopColor="#22D3EE" stopOpacity="0.45" />
            <stop offset="100%" stopColor="#8B5CF6" stopOpacity="0" />
          </radialGradient>
        </defs>
        <circle cx="180" cy="180" r="145" fill="none" stroke="rgba(56,189,248,0.16)" strokeDasharray="4 6" />
        <circle cx="180" cy="180" r="102" fill="none" stroke="rgba(139,92,246,0.28)" />
        <circle cx="180" cy="180" r="64" fill="url(#atlasCoreGlow)" />
        <g stroke="rgba(56,189,248,0.35)" strokeWidth="1.2">
          <line x1="180" y1="180" x2="108" y2="112" />
          <line x1="180" y1="180" x2="262" y2="118" />
          <line x1="180" y1="180" x2="254" y2="246" />
          <line x1="180" y1="180" x2="112" y2="248" />
          <line x1="108" y1="112" x2="262" y2="118" />
          <line x1="262" y1="118" x2="254" y2="246" />
          <line x1="112" y1="248" x2="254" y2="246" />
        </g>
        <circle cx="180" cy="180" r="12" fill="#22D3EE" />
        <circle cx="108" cy="112" r="7" fill="#8B5CF6" />
        <circle cx="262" cy="118" r="7" fill="#60A5FA" />
        <circle cx="254" cy="246" r="7" fill="#22D3EE" />
        <circle cx="112" cy="248" r="7" fill="#A78BFA" />
      </svg>
    </div>
  );
}

/**
 * Interactive 3D code-intelligence network rendered with React Three Fiber + Drei,
 * gracefully degrading to a static orbital SVG when WebGL or reduced motion is preferred.
 */
export default function HeroCodeNetwork3D({ className = '' }) {
  const canRender3D = useMemo(() => supportsWebGL() && !prefersReducedMotion(), []);
  const { isDark } = useTheme();

  if (!canRender3D) {
    return (
      <div className={className}>
        <StaticOrbitalFallback />
      </div>
    );
  }

  return (
    <div className={className}>
      <WebGLErrorBoundary fallback={<StaticOrbitalFallback />}>
        <Canvas
          dpr={[1, 1.75]}
          camera={{ position: [0, 0, 5.2], fov: 44 }}
          gl={{ antialias: true, alpha: true, powerPreference: 'high-performance' }}
        >
          <ambientLight intensity={isDark ? 0.65 : 0.95} />
          <pointLight position={[4, 4, 4]} intensity={isDark ? 2.2 : 1.6} color="#0284C7" />
          <pointLight position={[-4, -3, 2]} intensity={isDark ? 1.8 : 1.4} color="#7C3AED" />
          <CodeGraphCluster />
          <Sparkles
            count={45}
            scale={5.2}
            size={1.8}
            speed={0.35}
            opacity={isDark ? 0.45 : 0.35}
            color={isDark ? '#67E8F9' : '#0284C7'}
          />
          <OrbitControls
            enableZoom={false}
            enablePan={false}
            enableDamping
            dampingFactor={0.06}
            autoRotate
            autoRotateSpeed={0.4}
          />
        </Canvas>
      </WebGLErrorBoundary>
    </div>
  );
}
