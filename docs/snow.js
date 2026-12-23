(function () {
  var c = document.getElementById('snow');
  if (!c) return;
  var ctx = c.getContext('2d');
  var w, h, flakes = [];
  var reduce = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;
  function resize() {
    var d = window.devicePixelRatio || 1;
    w = c.width = innerWidth * d;
    h = c.height = innerHeight * d;
    c.style.width = innerWidth + 'px';
    c.style.height = innerHeight + 'px';
    var n = Math.min(120, Math.floor(innerWidth / 7));
    flakes = [];
    for (var i = 0; i < n; i++) {
      flakes.push({
        x: Math.random() * w, y: Math.random() * h,
        r: (Math.random() * 1.8 + 0.6) * d,
        s: (Math.random() * 0.6 + 0.25) * d,
        p: Math.random() * Math.PI * 2,
        a: Math.random() * 0.5 + 0.25
      });
    }
  }
  function draw() {
    ctx.clearRect(0, 0, w, h);
    for (var i = 0; i < flakes.length; i++) {
      var f = flakes[i];
      f.y += f.s; f.p += 0.01; f.x += Math.sin(f.p) * 0.4;
      if (f.y > h + 5) { f.y = -5; f.x = Math.random() * w; }
      ctx.beginPath();
      ctx.fillStyle = 'rgba(220,240,255,' + f.a + ')';
      ctx.arc(f.x, f.y, f.r, 0, 6.2832);
      ctx.fill();
    }
    if (!reduce) requestAnimationFrame(draw);
  }
  addEventListener('resize', resize);
  resize();
  draw();
})();
