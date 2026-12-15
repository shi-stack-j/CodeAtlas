import {
  Bot,
  ChevronRight,
  FileCode2,
  Folder,
  Network,
  Sparkles,
} from 'lucide-react';
import Badge from '../common/Badge';
import Button from '../common/Button';
import { RevealBlock } from '../common/MotionPrimitives';

const MOCK_TREE = [
  { name: 'controller/OrderController.java', active: false },
  { name: 'service/OrderService.java', active: true },
  { name: 'service/PaymentGatewayClient.java', active: false },
  { name: 'domain/Order.java', active: false },
  { name: 'repository/OrderRepository.java', active: false },
];

const CODE_LINES = [
  '@Service',
  'public class OrderService {',
  '    private final OrderRepository orderRepository;',
  '    private final PaymentGatewayClient paymentClient;',
  '',
  '    @Transactional',
  '    public Order placeOrder(CreateOrderRequest req) {',
  '        Order saved = orderRepository.save(',
  '            Order.createPending(req.customerId(), req.items())',
  '        );',
  '        boolean ok = paymentClient.authorize(saved.getId(), saved.getTotalAmount());',
  '        saved.markPaymentResult(ok ? CONFIRMED : PAYMENT_FAILED);',
  '        return orderRepository.save(saved);',
  '    }',
  '}',
];

export default function ProductPreviewSection() {
  return (
    <section id="product-preview" className="border-b border-slate-800/75 py-20 sm:py-24">
      <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
        <RevealBlock className="flex flex-col items-start justify-between gap-4 sm:flex-row sm:items-end">
          <div className="max-w-2xl">
            <p className="font-mono text-xs uppercase tracking-widest text-cyan-400">
              Product Preview
            </p>
            <h2 className="mt-2 font-display text-2xl font-bold tracking-tight text-white sm:text-3xl">
              One unified command surface for structure, code, and AI intelligence
            </h2>
          </div>
          <Button to="/workspace/sample" variant="secondary" size="sm">
            Open Interactive Sample
          </Button>
        </RevealBlock>

        <RevealBlock delay={0.08} className="atlas-glass mt-10 overflow-hidden rounded-2xl">
          {/* Window Chrome */}
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-800/80 bg-[#090F1E]/90 px-4 py-3">
            <div className="flex items-center gap-3">
              <div className="flex items-center gap-1.5" aria-hidden="true">
                <span className="h-2.5 w-2.5 rounded-full bg-rose-500/70" />
                <span className="h-2.5 w-2.5 rounded-full bg-amber-500/70" />
                <span className="h-2.5 w-2.5 rounded-full bg-emerald-500/70" />
              </div>
              <span className="font-mono text-xs text-slate-200">
                acme-commerce / order-management-service
              </span>
            </div>
            <div className="flex items-center gap-2">
              <Badge variant="cyan">Java 21</Badge>
              <Badge variant="blue">Spring Boot 3.4</Badge>
              <Badge variant="accent">Workspace Preview</Badge>
            </div>
          </div>

          {/* 4-Panel Workspace Mockup */}
          <div className="grid grid-cols-1 divide-y divide-slate-800/80 lg:grid-cols-12 lg:divide-x lg:divide-y-0">
            {/* 1. File Explorer */}
            <div className="bg-[#070B14]/80 p-4 lg:col-span-3">
              <div className="mb-3 flex items-center justify-between text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                <span>Explorer</span>
                <span className="font-mono text-cyan-400/80">src/main/java</span>
              </div>
              <div className="space-y-1 font-mono text-xs">
                <div className="flex items-center gap-1.5 rounded-md px-2 py-1 text-slate-200">
                  <Folder className="h-3.5 w-3.5 text-cyan-400" />
                  <span>com.acme.orders</span>
                </div>
                {MOCK_TREE.map((item) => (
                  <div
                    key={item.name}
                    className={`flex items-center gap-2 rounded-md px-2 py-1.5 pl-5 transition-colors ${
                      item.active
                        ? 'border border-cyan-500/35 bg-cyan-500/10 text-cyan-200'
                        : 'text-slate-400 hover:bg-slate-800/40 hover:text-slate-200'
                    }`}
                  >
                    <FileCode2
                      className={`h-3.5 w-3.5 shrink-0 ${
                        item.active ? 'text-cyan-400' : 'text-slate-500'
                      }`}
                    />
                    <span className="truncate">{item.name}</span>
                  </div>
                ))}
              </div>
            </div>

            {/* 2 & 3. Architecture Graph + Code Preview */}
            <div className="flex flex-col divide-y divide-slate-800/80 lg:col-span-6">
              <div className="bg-[#050912]/90 p-4">
                <div className="mb-3 flex items-center justify-between">
                  <div className="flex items-center gap-2 text-xs font-medium text-slate-100">
                    <Network className="h-3.5 w-3.5 text-violet-400" />
                    <span>Architecture Dependency Map</span>
                  </div>
                  <span className="font-mono text-[11px] text-slate-400">
                    5 components · 5 edges
                  </span>
                </div>

                <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3 sm:items-center">
                  <div className="rounded-xl border border-slate-800 bg-[#0B1222] p-3">
                    <p className="font-mono text-[10px] uppercase text-cyan-400">Controller</p>
                    <p className="mt-0.5 font-mono text-xs font-medium text-slate-100">
                      OrderController
                    </p>
                  </div>

                  <div className="flex flex-col items-center gap-1.5">
                    <div className="hidden items-center gap-1 font-mono text-[10px] text-cyan-400/70 sm:flex">
                      <span>delegates</span>
                      <ChevronRight className="h-3 w-3" />
                    </div>
                    <div className="w-full rounded-xl border border-violet-500/45 bg-violet-500/12 p-3 shadow-glow-violet">
                      <p className="font-mono text-[10px] uppercase text-violet-300">Service</p>
                      <p className="mt-0.5 font-mono text-xs font-semibold text-white">
                        OrderService
                      </p>
                    </div>
                  </div>

                  <div className="space-y-2">
                    <div className="rounded-xl border border-emerald-500/25 bg-[#0B1222] p-2.5">
                      <p className="font-mono text-[10px] uppercase text-emerald-400">Repository</p>
                      <p className="font-mono text-xs text-slate-200">OrderRepository</p>
                    </div>
                    <div className="rounded-xl border border-amber-500/25 bg-[#0B1222] p-2.5">
                      <p className="font-mono text-[10px] uppercase text-amber-400">Integration</p>
                      <p className="font-mono text-xs text-slate-200">PaymentGatewayClient</p>
                    </div>
                  </div>
                </div>
              </div>

              <div className="bg-[#070B14]/85 p-4">
                <div className="mb-2.5 flex items-center justify-between text-xs">
                  <span className="font-mono text-cyan-200">OrderService.java</span>
                  <span className="font-mono text-[11px] text-slate-500">
                    Java · Read-only viewer
                  </span>
                </div>
                <pre className="overflow-x-auto rounded-xl border border-slate-800/90 bg-[#04070D] p-3.5 font-mono text-[11.5px] leading-relaxed text-slate-300">
                  {CODE_LINES.map((line, index) => (
                    <div
                      key={index}
                      className={`flex gap-4 rounded px-1 ${
                        index === 6 ? 'bg-cyan-500/10 text-cyan-100' : ''
                      }`}
                    >
                      <span className="w-5 select-none text-right text-slate-600">{index + 1}</span>
                      <span>{line || ' '}</span>
                    </div>
                  ))}
                </pre>
              </div>
            </div>

            {/* 4. AI Assistant Panel */}
            <div className="flex flex-col justify-between bg-[#070B14]/80 p-4 lg:col-span-3">
              <div>
                <div className="mb-3 flex items-center justify-between">
                  <div className="flex items-center gap-2 text-xs font-medium text-slate-100">
                    <Bot className="h-3.5 w-3.5 text-cyan-400" />
                    <span>AI Assistant</span>
                  </div>
                  <Badge variant="cyan">RAG</Badge>
                </div>

                <div className="space-y-3 text-xs">
                  <div className="rounded-xl border border-cyan-500/25 bg-cyan-500/8 p-3 text-slate-200">
                    How are payment failures recorded during checkout?
                  </div>
                  <div className="rounded-xl border border-violet-500/30 bg-violet-500/8 p-3 leading-relaxed text-slate-300">
                    <div className="mb-1.5 flex items-center gap-1.5 text-[11px] font-medium text-violet-300">
                      <Sparkles className="h-3 w-3" />
                      <span>Cited Context</span>
                    </div>
                    <code className="font-mono text-[11px] text-cyan-300">OrderService.placeOrder</code>{' '}
                    persists the order as <code className="font-mono text-[11px]">PENDING</code>, invokes{' '}
                    <code className="font-mono text-[11px]">PaymentGatewayClient.authorize</code>, and
                    records <code className="font-mono text-[11px]">PAYMENT_FAILED</code> if declined.
                  </div>
                </div>
              </div>

              <div className="mt-4 rounded-xl border border-dashed border-slate-700/80 bg-[#04070D]/70 px-3 py-2 font-mono text-[10px] text-slate-400">
                Sample citation: OrderService.java · L6-L15
              </div>
            </div>
          </div>
        </RevealBlock>
      </div>
    </section>
  );
}
