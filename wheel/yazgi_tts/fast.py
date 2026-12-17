"""Fast single-utterance generation. TTS.generate launches ~16 small steps per 80 ms frame from Python (1 talker step,
15 code-predictor steps), so at batch size 1 the GPU mostly waits. Here one whole frame (talker step, level-1
sampling, levels 2-16) runs as one CUDA graph over fixed-size key/value buffers, and sampling uses the Gumbel-max
trick (the same distribution as torch.multinomial, but capturable). The text and voice prefix still runs eagerly.

    fast = FastTTS(model)                       # captures the graph on first use
    codes = fast.generate(encode(text), ref, spk=spk)
"""

import torch
import torch.nn.functional as F

from .model import rope


def gumbel_sample(logits, temperature, top_k=0):
    if temperature <= 0:
        return logits.argmax(-1)
    logits = logits.float() / temperature
    if top_k:
        cutoff = logits.topk(top_k, -1).values[..., -1:]
        logits = logits.masked_fill(logits < cutoff, float("-inf"))
    noise = -torch.log(-torch.log(torch.rand_like(logits).clamp_(1e-10, 1.0)))
    return (logits + noise).argmax(-1)


def block_step(block, x, pos, kc, vc, keys):
    """One token through `block` with its keys/values written into fixed buffers kc/vc [1, heads, slots, d] at slot
    `pos` (= its RoPE position); `keys` [1, 1, 1, slots] marks the valid slots."""
    b, t, c = x.shape
    q, k, v = block.qkv(block.n1(x)).view(b, t, 3, block.heads, c // block.heads).permute(2, 0, 3, 1, 4)
    q, k = rope(q, pos[:, None]), rope(k, pos[:, None])
    kc.index_copy_(2, pos[0], k)
    vc.index_copy_(2, pos[0], v)
    y = F.scaled_dot_product_attention(q, kc, vc, attn_mask=keys)
    x = x + block.out(y.transpose(1, 2).reshape(b, t, c))
    gate, value = block.up(block.n2(x)).chunk(2, dim=-1)
    return x + block.down(F.silu(gate) * value)


class FastTTS:
    def __init__(self, model, slots=1024, max_frames=600):
        self.model, self.slots, self.max_frames = model, slots, max_frames
        cfg, p = model.cfg, next(model.parameters())
        self.device, self.dtype = p.device, p.dtype
        hd, phd = cfg.dim // cfg.heads, cfg.pred_dim // cfg.pred_heads
        self.kc = [torch.zeros(1, cfg.heads, slots, hd, device=self.device, dtype=self.dtype) for _ in model.talker.blocks]
        self.vc = [torch.zeros_like(k) for k in self.kc]
        self.pkc = [torch.zeros(1, cfg.pred_heads, cfg.levels, phd, device=self.device, dtype=self.dtype)
                    for _ in model.predictor.blocks]
        self.pvc = [torch.zeros_like(k) for k in self.pkc]
        self.arange = torch.arange(slots, device=self.device)
        self.pmasks = [(torch.arange(cfg.levels, device=self.device) <= j)[None, None, None] for j in range(cfg.levels)]
        self.prev = torch.zeros(1, cfg.levels, dtype=torch.long, device=self.device)
        self.pos = torch.zeros(1, 1, dtype=torch.long, device=self.device)
        self.index = torch.zeros(1, dtype=torch.long, device=self.device)
        self.frames = torch.zeros(max_frames, cfg.levels, dtype=torch.long, device=self.device)
        self.stops = torch.zeros(max_frames, dtype=torch.bool, device=self.device)
        self.top_k = 50
        self.graph = None

    def _levels(self, h, first, pred_temperature):
        """Levels 2-16 for one frame through fixed predictor buffers: the talker state at slot 0, then level j's code
        at slot j + 1 predicts level j + 1 (as TTS._fill_levels)."""
        m = self.model

        def step(x, j):
            pos = torch.full((1, 1), j, dtype=torch.long, device=self.device)
            for i, block in enumerate(m.predictor.blocks):
                x = block_step(block, x, pos, self.pkc[i], self.pvc[i], self.pmasks[j])
            return m.predictor.norm(x)[:, -1]

        step(m.handoff(h)[:, None], 0)
        codes = [first]
        for j, head in enumerate(m.heads):
            out = step(m.pred_embed(codes[-1][:, None], level0=j)[:, None], j + 1)
            codes.append(gumbel_sample(head(out), pred_temperature))
        return torch.stack(codes, -1)

    def _frame(self, temperature, pred_temperature):
        """Feed the previous frame, sample the next one; all state lives in fixed tensors."""
        m = self.model
        x = m.frame(self.prev)[:, None]
        keys = (self.arange <= self.pos[0])[None, None, None]
        for i, block in enumerate(m.talker.blocks):
            x = block_step(block, x, self.pos, self.kc[i], self.vc[i], keys)
        h = m.talker.norm(x)[:, -1]
        first = gumbel_sample(m.first(h), temperature, self.top_k)
        frame = self._levels(h, first.clamp(max=m.cfg.codebook - 1), pred_temperature)
        self.frames.index_copy_(0, self.index, frame)
        self.stops.index_copy_(0, self.index, first == m.eos)
        self.prev.copy_(frame)
        self.pos.add_(1)
        self.index.add_(1)

    def _capture(self, temperature, pred_temperature):
        stream = torch.cuda.Stream()
        stream.wait_stream(torch.cuda.current_stream())
        with torch.cuda.stream(stream):
            for _ in range(3):
                self._frame(temperature, pred_temperature)
        torch.cuda.current_stream().wait_stream(stream)
        self.graph = torch.cuda.CUDAGraph()
        with torch.cuda.graph(self.graph):
            self._frame(temperature, pred_temperature)
        self.graph_temps = (temperature, pred_temperature)

    @torch.no_grad()
    def generate(self, text, ref, spk=None, max_frames=400, temperature=0.8, pred_temperature=0.3, use_ref=True,
                 check_every=8):
        parts = list(self.stream(text, ref, spk, max_frames, temperature, pred_temperature, use_ref, check_every))
        return torch.cat(parts) if parts else torch.zeros(0, self.model.cfg.levels, dtype=torch.long, device=self.device)

    @torch.no_grad()
    def stream(self, text, ref, spk=None, max_frames=400, temperature=0.8, pred_temperature=0.3, use_ref=True,
               check_every=8):
        """Like `generate`, but yields the new frames [n, 16] every `check_every` frames, as they are made. The buffers
        are shared, so finish (or close) one generator before starting another."""
        m = self.model
        max_frames = min(max_frames, self.max_frames)
        text = torch.as_tensor(text, device=self.device)[None]
        prefix, plen = m.prefix(text, torch.tensor([text.shape[1]], device=self.device), ref[None],
                                torch.ones(1, ref.shape[0], dtype=torch.bool, device=self.device),
                                None if spk is None else spk[None],
                                None if use_ref else torch.zeros(1, dtype=torch.bool, device=self.device))
        n = prefix.shape[1] + 1
        assert n + max_frames <= self.slots, "text too long for the buffers; split it (tts.frontend.sentences)"
        caches = [{} for _ in m.talker.blocks]
        x = torch.cat([prefix, m.bos[None, None]], 1)
        h = m.talker(x, torch.arange(n, device=self.device)[None], caches=caches)[:, -1]
        for i, c in enumerate(caches):
            self.kc[i][:, :, :n] = c["k"]
            self.vc[i][:, :, :n] = c["v"]
        first = gumbel_sample(m.first(h), temperature, self.top_k)
        if first.item() == m.eos:
            return
        frame = self._levels(h, first, pred_temperature)
        self.prev.copy_(frame); self.pos.fill_(n); self.index.zero_(); self.stops.zero_()
        self.frames[0] = frame[0]
        self.index.fill_(1)
        use_graph = self.device.type == "cuda"
        if use_graph and (self.graph is None or self.graph_temps != (temperature, pred_temperature)):
            saved = [t.clone() for t in (self.prev, self.pos, self.index)]
            self._capture(temperature, pred_temperature)
            for t, s in zip((self.prev, self.pos, self.index), saved):
                t.copy_(s)
            self.stops.zero_()
            for i, c in enumerate(caches):               # the warm-up wrote into the buffers; restore the prefix
                self.kc[i][:, :, :n] = c["k"]
                self.vc[i][:, :, :n] = c["v"]
        done, sent = 1, 0
        while done < max_frames:
            for _ in range(min(check_every, max_frames - done)):
                self.graph.replay() if use_graph else self._frame(temperature, pred_temperature)
                done += 1
            stops = self.stops[sent:done].nonzero()
            end = sent + int(stops[0]) if len(stops) else done
            if end > sent:
                yield self.frames[sent:end].clone()
            sent = end
            if len(stops):
                return
        if sent < done:
            yield self.frames[sent:done].clone()
