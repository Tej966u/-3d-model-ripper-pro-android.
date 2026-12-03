(function () {
  'use strict';
  if (window.__ripperV5Installed) return;
  window.__ripperV5Installed = true;
  window.allmodel = window.allmodel || [];
  var seen = new WeakSet();
  var log = function (m) { try { console.log('[3D Ripper V5 port] ' + m); } catch (_) {} };

  window.attachbody = function (obj) {
    try {
      if (!obj || typeof obj !== 'object' || seen.has(obj) || obj._faked === true) return;
      var attrs = obj._attributes;
      if (!attrs || !attrs.Vertex || !attrs.Vertex._elements) return;
      var name = (obj.stateset && obj.stateset._name) || obj._name ||
        (obj._parents && obj._parents[0] && obj._parents[0]._name) || '';
      if (!name || name === 'composer layer' || name === 'Ground - Geometry') return;
      seen.add(obj);
      obj._faked = true;
      window.allmodel.push(obj);
    } catch (e) { log('mesh hook error: ' + e); }
  };

  var saveimagecache2 = Object.create(null);
  var capturedTextureUrls = new Set();
  var pendingTexturePromises = [];

  function safeTextureName(value) {
    return String(value || 'texture').replace(/[^A-Za-z0-9._ -]/g, '_').slice(0, 90) || 'texture';
  }

  window.drawhookcanvas = function (resource, imageModel) {
    try {
      if (!resource || (resource.width === 128 && resource.height === 128) ||
          (resource.width === 32 && resource.height === 32) ||
          (resource.width === 64 && resource.height === 64)) return resource;
      if (!imageModel || !imageModel.attributes) return resource;
      var attrs = imageModel.attributes;
      var filename = safeTextureName(attrs.name || attrs.uid || 'texture');
      var url = resource.url, selected = resource, maxSize = 0;
      (attrs.images || []).forEach(function (img) {
        var alphaOk = resource.options && resource.options.format === 'A'
          ? img.options && img.options.format === 'A' : true;
        var divisor = img.width;
        while (divisor > 0 && divisor % 2 === 0) divisor /= 2;
        if (img.size > maxSize && alphaOk && divisor === 1) {
          maxSize = img.size; url = img.url; selected = img;
        }
      });
      if (url && !saveimagecache2[url]) saveimagecache2[url] = { name: filename, uid: attrs.uid || '' };
      return selected;
    } catch (e) { log('texture resource hook: ' + e); return resource; }
  };

  window.drawhookimg = function (gl, drawArgs) {
    try {
      var image = drawArgs && drawArgs[5];
      if (!image) return;
      var url = image.currentSrc || image.src;
      if (!url || !saveimagecache2[url] || capturedTextureUrls.has(url)) return;
      var width = image.width, height = image.height;
      if (!width || !height || width * height > 16777216) return;
      capturedTextureUrls.add(url);
      var pixels = new Uint8Array(width * height * 4);
      gl.readPixels(0, 0, width, height, gl.RGBA, gl.UNSIGNED_BYTE, pixels);
      var rowBytes = width * 4, temp = new Uint8Array(rowBytes);
      for (var y = 0; y < (height / 2 | 0); y++) {
        var top = y * rowBytes, bottom = (height - y - 1) * rowBytes;
        temp.set(pixels.subarray(top, top + rowBytes));
        pixels.copyWithin(top, bottom, bottom + rowBytes);
        pixels.set(temp, bottom);
      }
      var canvas = document.createElement('canvas');
      canvas.width = width; canvas.height = height;
      var ctx = canvas.getContext('2d');
      var imageData = ctx.createImageData(width, height);
      imageData.data.set(pixels); ctx.putImageData(imageData, 0, 0);
      var base = safeTextureName(saveimagecache2[url].name);
      pendingTexturePromises.push(new Promise(function (resolve) {
        canvas.toBlob(function (blob) {
          if (!blob) { log('PNG encoding failed for ' + base); resolve(); return; }
          blob.arrayBuffer().then(function (buffer) {
            var encoded = b64(new Uint8Array(buffer));
            window.__ripperTextureFiles = window.__ripperTextureFiles || [];
            window.__ripperTextureFiles.push({
              name: base.replace(/\\.(png|jpe?g)$/i, '') + '.png', data: encoded
            });
            log('captured texture ' + base); resolve();
          }).catch(function (e) { log('texture read failed: ' + e); resolve(); });
        }, 'image/png');
      }));
    } catch (e) { log('texture capture error: ' + e); }
  };

  function arr(x) { return x && x._elements ? Array.from(x._elements) : []; }
  function b64(bytes) {
    var s = '';
    var step = 0x8000;
    for (var i = 0; i < bytes.length; i += step)
      s += String.fromCharCode.apply(null, bytes.subarray(i, Math.min(i + step, bytes.length)));
    return btoa(s);
  }
  function makeMesh(obj, index, files) {
    var a = obj._attributes || {};
    var positions = new Float32Array(arr(a.Vertex));
    if (!positions.length || positions.length % 3) return false;
    var normals = new Float32Array(arr(a.Normal));
    var uvSource = a.TexCoord0 || a.TexCoord1 || a.TexCoord2 || a.TexCoord3 ||
      a.TexCoord4 || a.TexCoord5 || a.TexCoord6 || a.TexCoord7 || a.TexCoord8;
    var uvs = new Float32Array(arr(uvSource));
    var gltf = { asset:{version:'2.0',generator:'3D Model Ripper Pro Android — Sketchfab V5 port'},
      scene:0,scenes:[{nodes:[0]}],nodes:[{mesh:0,name:'model_'+index}],
      meshes:[{name:'model_'+index,primitives:[]}],buffers:[],bufferViews:[],accessors:[] };
    var parts=[], total=0;
    function add(data,target) {
      var pad=(4-total%4)%4;
      if(pad){parts.push(new Uint8Array(pad));total+=pad;}
      var bytes=new Uint8Array(data.buffer,data.byteOffset,data.byteLength);
      var view=gltf.bufferViews.length;
      gltf.bufferViews.push({buffer:0,byteOffset:total,byteLength:bytes.byteLength,target:target});
      parts.push(new Uint8Array(bytes));total+=bytes.byteLength;return view;
    }
    function accessor(view,component,count,type,min,max) {
      var x={bufferView:view,componentType:component,count:count,type:type};
      if(min)x.min=min;if(max)x.max=max;gltf.accessors.push(x);return gltf.accessors.length-1;
    }
    var lo=[Infinity,Infinity,Infinity],hi=[-Infinity,-Infinity,-Infinity];
    for(var p=0;p<positions.length;p+=3)for(var k=0;k<3;k++){lo[k]=Math.min(lo[k],positions[p+k]);hi[k]=Math.max(hi[k],positions[p+k]);}
    var attrs={POSITION:accessor(add(positions,34962),5126,positions.length/3,'VEC3',lo,hi)};
    if(normals.length===positions.length)attrs.NORMAL=accessor(add(normals,34962),5126,normals.length/3,'VEC3');
    if(uvs.length===positions.length/3*2)attrs.TEXCOORD_0=accessor(add(uvs,34962),5126,uvs.length/2,'VEC2');
    (obj._primitives||[]).forEach(function(pr) {
      if(!pr||!pr.indices)return;
      var indices=arr(pr.indices);if(!indices.length)return;
      var max=0;for(var q=0;q<indices.length;q++)max=Math.max(max,indices[q]);
      var data=max>65535?new Uint32Array(indices):new Uint16Array(indices);
      var iv=add(data,34963), ia=accessor(iv,max>65535?5125:5123,data.length,'SCALAR',[0],[max]);
      gltf.meshes[0].primitives.push({attributes:attrs,indices:ia,mode:pr.mode===5?5:4});
    });
    if(!gltf.meshes[0].primitives.length)return false;
    var bin=new Uint8Array(total),off=0;parts.forEach(function(part){bin.set(part,off);off+=part.length;});
    var base='model_'+index;gltf.buffers.push({uri:base+'.bin',byteLength:bin.length});
    files.push({name:base+'.gltf',data:btoa(unescape(encodeURIComponent(JSON.stringify(gltf,null,2))))});
    files.push({name:base+'.bin',data:b64(bin)});return true;
  }

  window.__ripperExport = function () {
    var files=[],ok=0;
    (window.allmodel||[]).forEach(function(obj){try{if(makeMesh(obj,ok,files))ok++;}catch(e){log('mesh skipped: '+e);}});
    if(!ok){log('No captured meshes yet. Keep the model viewer open and wait for it to finish rendering.');return;}
    var label=document.querySelector('.model-name__label');
    var name=(label&&label.textContent||document.title||'Sketchfab_Model').trim()
      .replace(/[\\\\/:*?"<>|]/g,'_').slice(0,100);
    Promise.all(pendingTexturePromises.slice()).then(function(){
      (window.__ripperTextureFiles||[]).forEach(function(file){files.push(file);});
      try {
        window.AndroidRipper.saveFiles(name,JSON.stringify(files));
        log('Export sent to Android: '+ok+' meshes, '+(window.__ripperTextureFiles||[]).length+' PNG textures');
      } catch(e){log('Android export bridge failed: '+e);}
    });
  };

  var patchPatterns = [
    {re:/A\.renderInto\(n,E,R/g, add:',i',label:'renderInto A'},
    {re:/g\.renderInto=function\(e,i,r/g,add:',image_data',label:'renderInto g'},
    {re:/t\.drawArrays\(t\.TRIANGLES,0,6\)/g,add:',window.drawhookimg&&window.drawhookimg(t,image_data)',label:'texture draw'},
    {re:/getResourceImage:function\(e,t\)\{/g,add:'getResourceImage:function(e,t){',label:'resource image'},
    {re:/this\._stateCache\.drawGeometry\(this\._graphicContext,t\)/g,add:'this._stateCache.drawGeometry(this._graphicContext,t);window.attachbody(t)',label:'geometry'}
  ];
  var patched = new Set();
  function intercept(script) {
    if (!script || script.__ripperSeen || !script.src ||
        !/(web\/dist\/|standaloneViewer)/.test(script.src)) return;
    script.__ripperSeen=true;
    var src=script.src, nonce=script.nonce||script.getAttribute('nonce');
    script.type='application/x-ripper-pending';
    fetch(src,{credentials:'include'}).then(function(r){if(!r.ok)throw Error('HTTP '+r.status);return r.text();})
    .then(function(code){
      var changed=false;
      patchPatterns.forEach(function(p){
        p.re.lastIndex=0;
        if(p.label==='resource image') {
          if(p.re.test(code)){p.re.lastIndex=0;code=code.replace(p.re,'getResourceImage:function(e,t){e=window.drawhookcanvas?window.drawhookcanvas(e,this._imageModel):e;');changed=true;log('patched '+p.label);}
        } else if(p.re.test(code)){
          p.re.lastIndex=0;code=code.replace(p.re,function(m){return m+p.add;});changed=true;log('patched '+p.label);
        }
      });
      if(!changed)log('viewer bundle found but known V5 hook signatures did not match: '+src);
      var replacement=document.createElement('script');if(nonce)replacement.setAttribute('nonce',nonce);
      replacement.text=code;replacement.dataset.ripperPatched='1';
      (document.head||document.documentElement).appendChild(replacement);script.remove();
      patched.add(src);
    }).catch(function(e){log('viewer bundle interception failed: '+e);script.type='text/javascript';script.src=src;});
  }
  var originalAppend=Node.prototype.appendChild, originalInsert=Node.prototype.insertBefore;
  Node.prototype.appendChild=function(node){if(node&&node.tagName==='SCRIPT')intercept(node);return originalAppend.call(this,node);};
  Node.prototype.insertBefore=function(node,ref){if(node&&node.tagName==='SCRIPT')intercept(node);return originalInsert.call(this,node,ref);};
  new MutationObserver(function(ms){ms.forEach(function(m){m.addedNodes.forEach(function(n){if(n.tagName==='SCRIPT')intercept(n);if(n.querySelectorAll)n.querySelectorAll('script').forEach(intercept);});});})
    .observe(document,{childList:true,subtree:true});
  function addButton(){
    var bar=document.querySelector('.titlebar');
    if(!bar||document.getElementById('__ripper_v5_download'))return;
    var b=document.createElement('button');b.id='__ripper_v5_download';b.textContent='DOWNLOAD GLTF';
    b.style.cssText='margin:4px 8px;padding:7px 12px;color:#fff;background:#b3261e;border:0;border-radius:4px;font-weight:bold;z-index:999999';
    b.addEventListener('click',window.__ripperExport);bar.appendChild(b);
  }
  setInterval(addButton,3000);
  log('document-start hook installed');
})();